package moe.chenxy.hyperpods.utils

import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FixedSpatialAudioControllerTest {
    private class FakeRoot {
        private var enabled = false
        private var desired = 1
        var routeAvailable = true
        var timeout = false
        val commands = mutableListOf<String>()

        fun useOtherMode() {
            enabled = true
            desired = 1
        }

        fun run(command: String): RawRootResult {
            commands += command
            if (timeout) return RawRootResult(-1, "", timedOut = true)
            val mode = when {
                command.endsWith("'probe'") -> "probe"
                command.endsWith("'enable-fixed'") -> "enable-fixed"
                else -> "disable-fixed"
            }
            if (mode == "enable-fixed" && enabled) return mismatch()
            if (mode == "disable-fixed" && (!enabled || desired != -1)) return mismatch()
            when (mode) {
                "enable-fixed" -> {
                    enabled = true
                    desired = -1
                }
                "disable-fixed" -> {
                    desired = -1
                    enabled = false
                }
            }
            if (!routeAvailable && mode == "probe") {
                return RawRootResult(
                    0,
                    "ok=true\nenabled=$enabled\ndesired=$desired\nactual=$desired\n",
                    timedOut = false,
                )
            }
            return RawRootResult(
                0,
                "ok=true\nenabled=$enabled\ndesired=$desired\nactual=$desired\n",
                timedOut = false,
            )
        }

        private fun mismatch() = RawRootResult(
            1,
            "ok=false\nerror=mismatch\nenabled=$enabled\ndesired=$desired\nactual=$desired\n",
            timedOut = false,
        )
    }

    private fun controller(root: FakeRoot): FixedSpatialAudioController =
        FixedSpatialAudioController(
            apkPathProvider = { "/data/app/base.apk" },
            a2dpRouteAvailable = { root.routeAvailable },
            runner = root::run,
            ioDispatcher = Dispatchers.Unconfined,
        )

    @Test fun probeAndEnableThenDisableUpdateConfirmedState() {
        val root = FakeRoot()
        val controller = controller(root)
        controller.requestProbe()
        assertEquals(FixedSpatialAudioState.OFF, controller.state.value.state)
        assertFalse(controller.state.value.busy)
        assertNull(controller.state.value.error)

        controller.requestEnable()
        assertEquals(FixedSpatialAudioState.ON_FIXED, controller.state.value.state)
        assertNull(controller.state.value.error)
        controller.requestDisable()
        assertEquals(FixedSpatialAudioState.OFF, controller.state.value.state)
        assertNull(controller.state.value.error)
        assertEquals(3, root.commands.size)
        assertTrue(root.commands[1].endsWith("'enable-fixed'"))
        assertTrue(root.commands[2].endsWith("'disable-fixed'"))
    }

    @Test fun enableWithoutA2dpRouteNeverWrites() {
        val root = FakeRoot()
        root.routeAvailable = false
        val controller = controller(root)
        controller.requestProbe()
        controller.requestEnable()
        assertEquals(FixedSpatialAudioState.OFF, controller.state.value.state)
        assertEquals(FixedSpatialAudioError.ROUTE_UNAVAILABLE, controller.state.value.error)
        assertEquals(1, root.commands.size)
    }

    @Test fun otherModeIsReadOnlyAndTimeoutIsUnavailable() {
        val root = FakeRoot()
        root.useOtherMode()
        val controller = controller(root)
        controller.requestProbe()
        assertEquals(FixedSpatialAudioState.OTHER_MODE, controller.state.value.state)
        val probesBefore = root.commands.size
        controller.requestEnable()
        assertEquals(FixedSpatialAudioState.OTHER_MODE, controller.state.value.state)
        assertTrue(root.commands.none { it.endsWith("'enable-fixed'") })
        assertEquals(probesBefore + 1, root.commands.size)
        root.timeout = true
        controller.requestProbe()
        assertEquals(FixedSpatialAudioState.UNAVAILABLE, controller.state.value.state)
        assertEquals(FixedSpatialAudioError.TIMEOUT, controller.state.value.error)
        assertFalse(controller.state.value.busy)
    }

    @Test fun otherSpatialModeGetsItsOwnState() {
        val controller = FixedSpatialAudioController(
            apkPathProvider = { "/data/app/base.apk" },
            a2dpRouteAvailable = { true },
            runner = {
                RawRootResult(
                    0,
                    "ok=true\nenabled=true\ndesired=1\nactual=1\n",
                    timedOut = false,
                )
            },
            ioDispatcher = Dispatchers.Unconfined,
        )
        controller.requestProbe()
        assertEquals(FixedSpatialAudioState.OTHER_MODE, controller.state.value.state)
    }
}
