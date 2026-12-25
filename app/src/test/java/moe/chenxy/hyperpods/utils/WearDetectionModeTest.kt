package moe.chenxy.hyperpods.utils

import moe.chenxy.hyperpods.pods.EarDetectionStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WearDetectionModeTest {
    @Test fun singleEarKeepsTheExistingCaseAwareRule() {
        val mode = WearDetectionMode.SINGLE_EAR
        assertFalse(mode.isReady(EarDetectionStatus.IN_EAR, EarDetectionStatus.OUT_OF_EAR))
        assertTrue(mode.isReady(EarDetectionStatus.IN_EAR, EarDetectionStatus.IN_EAR))
        assertTrue(mode.isReady(EarDetectionStatus.IN_EAR, EarDetectionStatus.IN_CASE))
        assertFalse(mode.isReady(EarDetectionStatus.IN_CASE, EarDetectionStatus.OUT_OF_EAR))
        assertFalse(mode.isReady(EarDetectionStatus.OUT_OF_EAR, EarDetectionStatus.OUT_OF_EAR))
    }

    @Test fun bothEarKeepsPlayingWhileEitherEarbudRemainsInEar() {
        val mode = WearDetectionMode.BOTH_EARS
        assertTrue(mode.isReady(EarDetectionStatus.IN_EAR, EarDetectionStatus.OUT_OF_EAR))
        assertTrue(mode.isReady(EarDetectionStatus.IN_CASE, EarDetectionStatus.IN_EAR))
        assertFalse(mode.isReady(EarDetectionStatus.OUT_OF_EAR, EarDetectionStatus.IN_CASE))
    }

    @Test fun wireAndSelectorMappingsRejectUnknownValues() {
        assertEquals(WearDetectionMode.SINGLE_EAR, WearDetectionMode.fromWire("single"))
        assertEquals(WearDetectionMode.BOTH_EARS, WearDetectionMode.fromSelectedIndex(1))
        assertNull(WearDetectionMode.fromWire("off"))
        assertNull(WearDetectionMode.fromSelectedIndex(2))
        assertNull(WearDetectionMode.fromSelectedIndex(-1))
    }
}
