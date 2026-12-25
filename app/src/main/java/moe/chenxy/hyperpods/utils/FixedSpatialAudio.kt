package moe.chenxy.hyperpods.utils

/**
 * Root protocol and state classification for the system fixed spatial audio
 * switch. This file stays free of Android framework types so it can be tested
 * on the JVM.
 */
enum class FixedSpatialAudioState {
    UNKNOWN,
    OFF,
    ON_FIXED,
    OTHER_MODE,
    UNAVAILABLE,
}

enum class FixedSpatialAudioError {
    ROOT_ACCESS,
    TIMEOUT,
    UNSUPPORTED,
    UNAVAILABLE,
    FAILED,
    MISMATCH,
    PARSE,
    ROUTE_UNAVAILABLE,
}

data class FixedSpatialAudioUiState(
    val state: FixedSpatialAudioState = FixedSpatialAudioState.UNKNOWN,
    val busy: Boolean = false,
    val error: FixedSpatialAudioError? = null,
)

data class SpatializerState(
    val enabled: Boolean,
    val desiredHeadTrackingMode: Int,
    val actualHeadTrackingMode: Int,
)

sealed interface FixedSpatialAudioResult {
    data class State(val state: SpatializerState) : FixedSpatialAudioResult
    data class Failure(
        val error: FixedSpatialAudioError,
        val state: SpatializerState? = null,
    ) : FixedSpatialAudioResult
}

enum class FixedSpatialAudioCommand(val wireValue: String) {
    PROBE("probe"),
    ENABLE_FIXED("enable-fixed"),
    DISABLE_FIXED("disable-fixed"),
}

object FixedSpatialAudio {
    const val DISABLED_HEAD_TRACKING_MODE = -1
    const val ROOT_ENTRY_CLASS = "moe.chenxy.hyperpods.SpatializerRootCommand"
    const val OUTPUT_LIMIT = 4096

    private const val MIN_HEAD_TRACKING_MODE = -1
    private const val MAX_HEAD_TRACKING_MODE = 16
    private val keys = setOf("ok", "error", "enabled", "desired", "actual")
    private val stateKeys = listOf("enabled", "desired", "actual")

    fun classify(state: SpatializerState): FixedSpatialAudioState = when {
        !state.enabled -> FixedSpatialAudioState.OFF
        state.desiredHeadTrackingMode == DISABLED_HEAD_TRACKING_MODE ->
            FixedSpatialAudioState.ON_FIXED
        else -> FixedSpatialAudioState.OTHER_MODE
    }

    fun expectedState(command: FixedSpatialAudioCommand): FixedSpatialAudioState? =
        when (command) {
            FixedSpatialAudioCommand.PROBE -> null
            FixedSpatialAudioCommand.ENABLE_FIXED -> FixedSpatialAudioState.ON_FIXED
            FixedSpatialAudioCommand.DISABLE_FIXED -> FixedSpatialAudioState.OFF
        }

    /** Returns a single-quoted POSIX argument, or null for unsafe input. */
    fun quoteArg(value: String): String? {
        if (value.any { it == '\u0000' || it == '\n' || it == '\r' }) return null
        return "'" + value.replace("'", "'\\''") + "'"
    }

    fun buildRootCommand(
        apkPath: String,
        command: FixedSpatialAudioCommand,
        entryClass: String = ROOT_ENTRY_CLASS,
    ): String? {
        if (apkPath.isBlank() || entryClass.isBlank()) return null
        val quotedApk = quoteArg(apkPath) ?: return null
        val quotedClass = quoteArg(entryClass) ?: return null
        val quotedCommand = quoteArg(command.wireValue) ?: return null
        return "CLASSPATH=$quotedApk exec /system/bin/app_process /system/bin " +
            "$quotedClass $quotedCommand"
    }

    /**
     * Parses the helper's strict key/value protocol. Non-zero exits without a
     * protocol response are attributed to root access or helper startup, never
     * localized stderr text.
     */
    fun parseRootOutput(
        exitCode: Int,
        output: String,
        timedOut: Boolean,
    ): FixedSpatialAudioResult {
        if (timedOut) {
            return FixedSpatialAudioResult.Failure(FixedSpatialAudioError.TIMEOUT)
        }
        if (output.length > OUTPUT_LIMIT) {
            return FixedSpatialAudioResult.Failure(FixedSpatialAudioError.PARSE)
        }
        val lines = output.split('\n').map { it.trimEnd('\r') }
        if (exitCode != 0 && lines.none { it.startsWith("ok=") }) {
            return FixedSpatialAudioResult.Failure(FixedSpatialAudioError.ROOT_ACCESS)
        }
        val fields = linkedMapOf<String, String>()
        for (line in lines) {
            if (line.isBlank()) continue
            val separator = line.indexOf('=')
            if (separator <= 0) {
                return FixedSpatialAudioResult.Failure(FixedSpatialAudioError.PARSE)
            }
            val key = line.substring(0, separator)
            val value = line.substring(separator + 1)
            if (key !in keys || fields.put(key, value) != null) {
                return FixedSpatialAudioResult.Failure(FixedSpatialAudioError.PARSE)
            }
        }
        val ok = fields["ok"]?.toBooleanStrictOrNull()
            ?: return FixedSpatialAudioResult.Failure(FixedSpatialAudioError.PARSE)
        val present = stateKeys.filter { it in fields }
        val state = if (present.isEmpty()) {
            null
        } else {
            if (present.size != stateKeys.size) {
                return FixedSpatialAudioResult.Failure(FixedSpatialAudioError.PARSE)
            }
            val enabled = fields["enabled"]?.toBooleanStrictOrNull()
                ?: return FixedSpatialAudioResult.Failure(FixedSpatialAudioError.PARSE)
            val desired = fields["desired"]?.toIntOrNull()
                ?.takeIf { it in MIN_HEAD_TRACKING_MODE..MAX_HEAD_TRACKING_MODE }
                ?: return FixedSpatialAudioResult.Failure(FixedSpatialAudioError.PARSE)
            val actual = fields["actual"]?.toIntOrNull()
                ?.takeIf { it in MIN_HEAD_TRACKING_MODE..MAX_HEAD_TRACKING_MODE }
                ?: return FixedSpatialAudioResult.Failure(FixedSpatialAudioError.PARSE)
            SpatializerState(enabled, desired, actual)
        }
        val errorToken = fields["error"]
        if (ok) {
            if (errorToken != null || state == null || exitCode != 0) {
                return FixedSpatialAudioResult.Failure(FixedSpatialAudioError.PARSE, state)
            }
            return FixedSpatialAudioResult.State(state)
        }
        val error = when (errorToken) {
            "unsupported" -> FixedSpatialAudioError.UNSUPPORTED
            "denied" -> FixedSpatialAudioError.ROOT_ACCESS
            "service_unavailable" -> FixedSpatialAudioError.UNAVAILABLE
            "failed" -> FixedSpatialAudioError.FAILED
            "mismatch" -> FixedSpatialAudioError.MISMATCH
            "invalid" -> FixedSpatialAudioError.FAILED
            else -> return FixedSpatialAudioResult.Failure(FixedSpatialAudioError.PARSE, state)
        }
        if (error == FixedSpatialAudioError.MISMATCH && state == null) {
            return FixedSpatialAudioResult.Failure(FixedSpatialAudioError.PARSE)
        }
        return FixedSpatialAudioResult.Failure(error, state)
    }
}
