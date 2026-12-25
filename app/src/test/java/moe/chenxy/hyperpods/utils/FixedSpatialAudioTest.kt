package moe.chenxy.hyperpods.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FixedSpatialAudioTest {
    private val off = SpatializerState(false, 1, 0)
    private val fixed = SpatializerState(true, -1, -1)
    private val other = SpatializerState(true, 1, 1)

    private fun success(state: SpatializerState) =
        "ok=true\nenabled=${state.enabled}\ndesired=${state.desiredHeadTrackingMode}\n" +
            "actual=${state.actualHeadTrackingMode}\n"

    private fun failure(token: String, state: SpatializerState? = null): String {
        val stateLines = state?.let {
            "enabled=${it.enabled}\ndesired=${it.desiredHeadTrackingMode}\n" +
                "actual=${it.actualHeadTrackingMode}\n"
        }.orEmpty()
        return "ok=false\nerror=$token\n$stateLines"
    }

    @Test fun stateClassificationUsesTheSystemEnabledFlagAndDesiredMode() {
        assertEquals(FixedSpatialAudioState.OFF, FixedSpatialAudio.classify(off))
        assertEquals(FixedSpatialAudioState.ON_FIXED, FixedSpatialAudio.classify(fixed))
        assertEquals(FixedSpatialAudioState.OTHER_MODE, FixedSpatialAudio.classify(other))
        assertNull(FixedSpatialAudio.expectedState(FixedSpatialAudioCommand.PROBE))
        assertEquals(FixedSpatialAudioState.ON_FIXED,
            FixedSpatialAudio.expectedState(FixedSpatialAudioCommand.ENABLE_FIXED))
        assertEquals(FixedSpatialAudioState.OFF,
            FixedSpatialAudio.expectedState(FixedSpatialAudioCommand.DISABLE_FIXED))
    }

    @Test fun shellQuotingRejectsControlCharacters() {
        assertEquals("'/data/app/base.apk'", FixedSpatialAudio.quoteArg("/data/app/base.apk"))
        assertEquals("'a'\\''b'", FixedSpatialAudio.quoteArg("a'b"))
        assertNull(FixedSpatialAudio.quoteArg("a\nb"))
        assertNull(FixedSpatialAudio.quoteArg("a\rb"))
        assertNull(FixedSpatialAudio.quoteArg("a\u0000b"))
    }

    @Test fun rootCommandQuotesEveryVariableArgument() {
        assertEquals(
            "CLASSPATH='/data/app/base.apk' exec /system/bin/app_process /system/bin " +
                "'moe.chenxy.hyperpods.SpatializerRootCommand' 'enable-fixed'",
            FixedSpatialAudio.buildRootCommand(
                "/data/app/base.apk",
                FixedSpatialAudioCommand.ENABLE_FIXED,
            ),
        )
        assertNull(FixedSpatialAudio.buildRootCommand(
            "/data/app/a\nb.apk",
            FixedSpatialAudioCommand.PROBE,
        ))
        assertNull(FixedSpatialAudio.buildRootCommand(
            " ",
            FixedSpatialAudioCommand.PROBE,
        ))
    }

    @Test fun parsesStrictSuccessAndMismatchResponses() {
        assertEquals(FixedSpatialAudioResult.State(fixed),
            FixedSpatialAudio.parseRootOutput(0, success(fixed), false))
        assertEquals(FixedSpatialAudioResult.Failure(
            FixedSpatialAudioError.MISMATCH, off),
            FixedSpatialAudio.parseRootOutput(1, failure("mismatch", off), false))
        assertEquals(FixedSpatialAudioResult.Failure(
            FixedSpatialAudioError.ROOT_ACCESS),
            FixedSpatialAudio.parseRootOutput(1, "permission denied\n", false))
        assertEquals(FixedSpatialAudioResult.Failure(
            FixedSpatialAudioError.TIMEOUT),
            FixedSpatialAudio.parseRootOutput(-1, "", true))
    }

    @Test fun malformedOrInconsistentProtocolIsRejected() {
        assertEquals(FixedSpatialAudioError.PARSE,
            (FixedSpatialAudio.parseRootOutput(0, "", false) as FixedSpatialAudioResult.Failure).error)
        assertEquals(FixedSpatialAudioError.PARSE,
            (FixedSpatialAudio.parseRootOutput(
                0,
                "ok=true\nenabled=false\nenabled=false\ndesired=-1\nactual=-1\n",
                false,
            ) as FixedSpatialAudioResult.Failure).error)
        assertEquals(FixedSpatialAudioError.PARSE,
            (FixedSpatialAudio.parseRootOutput(
                0,
                "ok=true\nenabled=false\ndesired=-1\nunknown=1\n",
                false,
            ) as FixedSpatialAudioResult.Failure).error)
        assertEquals(FixedSpatialAudioError.PARSE,
            (FixedSpatialAudio.parseRootOutput(
                0,
                "ok=true\nenabled=false\ndesired=-1\nactual=17\n",
                false,
            ) as FixedSpatialAudioResult.Failure).error)
        assertEquals(FixedSpatialAudioError.PARSE,
            (FixedSpatialAudio.parseRootOutput(
                1,
                success(fixed),
                false,
            ) as FixedSpatialAudioResult.Failure).error)
        assertEquals(FixedSpatialAudioError.PARSE,
            (FixedSpatialAudio.parseRootOutput(
                1,
                failure("mismatch"),
                false,
            ) as FixedSpatialAudioResult.Failure).error)
        assertEquals(FixedSpatialAudioError.PARSE,
            (FixedSpatialAudio.parseRootOutput(
                0,
                success(fixed) + "x".repeat(FixedSpatialAudio.OUTPUT_LIMIT),
                false,
            ) as FixedSpatialAudioResult.Failure).error)
    }

    @Test fun allFixedErrorTokensMapToUserFacingFailureKinds() {
        val expected = mapOf(
            "unsupported" to FixedSpatialAudioError.UNSUPPORTED,
            "denied" to FixedSpatialAudioError.ROOT_ACCESS,
            "service_unavailable" to FixedSpatialAudioError.UNAVAILABLE,
            "failed" to FixedSpatialAudioError.FAILED,
            "invalid" to FixedSpatialAudioError.FAILED,
        )
        for ((token, error) in expected) {
            val result = FixedSpatialAudio.parseRootOutput(1, failure(token), false)
            assertEquals(FixedSpatialAudioResult.Failure(error), result)
        }
        assertEquals(FixedSpatialAudioError.PARSE,
            (FixedSpatialAudio.parseRootOutput(
                1,
                failure("unknown"),
                false,
            ) as FixedSpatialAudioResult.Failure).error)
    }
}
