package moe.chenxy.hyperpods.utils

import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioDeviceInfo
import android.media.AudioManager
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal data class RawRootResult(
    val exitCode: Int,
    val output: String,
    val timedOut: Boolean,
    val failedToStart: Boolean = false,
)

/**
 * Process-scoped, single-flight owner of the inline fixed spatial audio row.
 * Root commands are short-lived; this controller never runs a resident root
 * service and never re-applies state when the app starts.
 */
class FixedSpatialAudioController internal constructor(
    private val apkPathProvider: () -> String?,
    private val a2dpRouteAvailable: () -> Boolean,
    private val runner: (String) -> RawRootResult,
    ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    constructor(context: Context) : this(
        apkPathProvider = { apkPathOf(context.applicationContext) },
        a2dpRouteAvailable = { hasA2dpOutput(context.applicationContext) },
        runner = { command -> runRootProcess(command) },
    )

    private val scope = CoroutineScope(SupervisorJob() + ioDispatcher)
    private val _state = MutableStateFlow(FixedSpatialAudioUiState())
    val state: StateFlow<FixedSpatialAudioUiState> = _state.asStateFlow()

    private val lock = Any()
    private var active = false
    private var pendingProbe = false
    private var pendingMutation: Request.Mutation? = null

    fun requestProbe() = enqueue(Request.Probe)

    fun requestEnable() = enqueue(Request.Mutation(enable = true))

    fun requestDisable() = enqueue(Request.Mutation(enable = false))

    private fun enqueue(request: Request) {
        var start = false
        synchronized(lock) {
            if (active) {
                when (request) {
                    Request.Probe -> pendingProbe = true
                    is Request.Mutation -> pendingMutation = request
                }
            } else {
                active = true
                start = true
            }
        }
        if (start) scope.launch { runLoop(request) }
    }

    private suspend fun runLoop(first: Request) {
        var next: Request? = first
        while (next != null) {
            _state.update { it.copy(busy = true) }
            try {
                execute(next)
            } catch (_: Throwable) {
                _state.value = FixedSpatialAudioUiState(
                    state = FixedSpatialAudioState.UNAVAILABLE,
                    busy = true,
                    error = FixedSpatialAudioError.FAILED,
                )
            }
            next = synchronized(lock) {
                val pending = when {
                    pendingMutation != null ->
                        pendingMutation.also { pendingMutation = null }
                    pendingProbe -> Request.Probe.also { pendingProbe = false }
                    else -> null
                }
                if (pending == null) {
                    active = false
                    _state.update { it.copy(busy = false) }
                }
                pending
            }
        }
    }

    private fun execute(request: Request) {
        when (request) {
            Request.Probe -> executeProbe()
            is Request.Mutation -> executeMutation(request.enable)
        }
    }

    private fun executeProbe() {
        applyResult(
            command = FixedSpatialAudioCommand.PROBE,
            expected = null,
        )
    }

    private fun executeMutation(enable: Boolean) {
        val current = _state.value.state
        val allowed = if (enable) {
            current == FixedSpatialAudioState.OFF
        } else {
            current == FixedSpatialAudioState.ON_FIXED
        }
        if (!allowed) {
            // The confirmed state changed under the user; refresh without writing.
            executeProbe()
            return
        }
        if (enable && !a2dpRouteAvailable()) {
            _state.update { it.copy(error = FixedSpatialAudioError.ROUTE_UNAVAILABLE) }
            return
        }
        applyResult(
            command = if (enable) {
                FixedSpatialAudioCommand.ENABLE_FIXED
            } else {
                FixedSpatialAudioCommand.DISABLE_FIXED
            },
            expected = FixedSpatialAudio.expectedState(
                if (enable) {
                    FixedSpatialAudioCommand.ENABLE_FIXED
                } else {
                    FixedSpatialAudioCommand.DISABLE_FIXED
                },
            ),
        )
    }

    private fun applyResult(
        command: FixedSpatialAudioCommand,
        expected: FixedSpatialAudioState?,
    ) {
        val result = runCommand(command)
        when (result) {
            is FixedSpatialAudioResult.State -> {
                val actual = FixedSpatialAudio.classify(result.state)
                if (expected != null && actual != expected) {
                    _state.update {
                        it.copy(
                            state = actual,
                            error = FixedSpatialAudioError.MISMATCH,
                        )
                    }
                } else {
                    _state.update {
                        it.copy(state = actual, error = null)
                    }
                }
            }
            is FixedSpatialAudioResult.Failure -> {
                val actual = result.state?.let(FixedSpatialAudio::classify)
                _state.update {
                    it.copy(
                        state = actual ?: FixedSpatialAudioState.UNAVAILABLE,
                        error = result.error,
                    )
                }
            }
        }
    }

    private fun runCommand(command: FixedSpatialAudioCommand): FixedSpatialAudioResult {
        val apkPath = apkPathProvider()?.takeIf { it.isNotBlank() }
            ?: return FixedSpatialAudioResult.Failure(FixedSpatialAudioError.FAILED)
        val commandLine = FixedSpatialAudio.buildRootCommand(apkPath, command)
            ?: return FixedSpatialAudioResult.Failure(FixedSpatialAudioError.FAILED)
        val raw = try {
            runner(commandLine)
        } catch (_: Throwable) {
            return FixedSpatialAudioResult.Failure(FixedSpatialAudioError.ROOT_ACCESS)
        }
        if (raw.failedToStart) {
            return FixedSpatialAudioResult.Failure(FixedSpatialAudioError.ROOT_ACCESS)
        }
        return FixedSpatialAudio.parseRootOutput(raw.exitCode, raw.output, raw.timedOut)
    }

    private sealed interface Request {
        data object Probe : Request
        data class Mutation(val enable: Boolean) : Request
    }

    companion object {
        private const val APP_TIMEOUT_MS = 15_000L

        @Volatile
        private var instance: FixedSpatialAudioController? = null

        fun get(context: Context): FixedSpatialAudioController =
            instance ?: synchronized(this) {
                instance ?: FixedSpatialAudioController(context.applicationContext).also {
                    instance = it
                }
            }

        private fun apkPathOf(context: Context): String? = try {
            context.packageManager.getApplicationInfo(
                context.packageName,
                PackageManager.ApplicationInfoFlags.of(0),
            ).sourceDir
        } catch (_: Exception) {
            null
        }

        private fun hasA2dpOutput(context: Context): Boolean = try {
            context.getSystemService(AudioManager::class.java)
                ?.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
                ?.any { it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP } == true
        } catch (_: RuntimeException) {
            false
        }
    }
}

private fun runRootProcess(command: String): RawRootResult {
    val process = try {
        ProcessBuilder("su", "-c", command)
            .redirectErrorStream(true)
            .start()
    } catch (_: Exception) {
        return RawRootResult(
            exitCode = -1,
            output = "",
            timedOut = false,
            failedToStart = true,
        )
    }
    try {
        if (!process.waitFor(15_000L, TimeUnit.MILLISECONDS)) {
            process.destroyForcibly()
            return RawRootResult(exitCode = -1, output = "", timedOut = true)
        }
        val output = try {
            process.inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
                val builder = StringBuilder()
                val buffer = CharArray(512)
                while (builder.length <= FixedSpatialAudio.OUTPUT_LIMIT) {
                    val count = reader.read(buffer)
                    if (count < 0) break
                    builder.append(buffer, 0, count)
                }
                builder.toString()
            }
        } catch (_: Exception) {
            ""
        }
        return RawRootResult(
            exitCode = process.exitValue(),
            output = output,
            timedOut = false,
        )
    } catch (_: InterruptedException) {
        process.destroyForcibly()
        Thread.currentThread().interrupt()
        return RawRootResult(exitCode = -1, output = "", timedOut = true)
    } finally {
        if (process.isAlive) process.destroyForcibly()
    }
}
