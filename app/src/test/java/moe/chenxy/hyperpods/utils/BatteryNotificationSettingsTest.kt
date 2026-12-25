package moe.chenxy.hyperpods.utils

import org.junit.Assert.*
import org.junit.Test

class BatteryNotificationSettingsTest {
    private val settings = BatteryNotificationSettings(lowReminderEnabled = false)

    @Test fun validThresholdEditsPreserveReminderSwitches() {
        assertEquals(settings.copy(lowThreshold = 10, mediumThreshold = 60),
            settings.withThresholds("10", "60"))
        assertEquals(settings.copy(lowThreshold = 1, mediumThreshold = 99),
            settings.withThresholds("1", "99"))
    }

    @Test fun invalidEditsNeverReplaceSavedSettings() {
        for ((low, medium) in listOf("" to "50", "x" to "50", "0" to "50",
            "20" to "100", "50" to "50", "60" to "50", "1.5" to "50",
            "9999999999999" to "50")) {
            assertNull("$low / $medium", settings.withThresholds(low, medium))
        }
        assertEquals(20, settings.lowThreshold)
        assertEquals(50, settings.mediumThreshold)
        assertFalse(settings.lowReminderEnabled)
    }

    @Test fun highBandIsWhiteAndOtherBandsStayUnchanged() {
        val settings = BatteryNotificationSettings(lowThreshold = 20, mediumThreshold = 50,
            lowReminderEnabled = false)

        assertEquals(0xffb0b4bd.toInt(), settings.color(null))
        assertEquals(0xffb0b4bd.toInt(), settings.color(-1))
        assertEquals(0xffb0b4bd.toInt(), settings.color(101))
        assertEquals(0xffff625b.toInt(), settings.color(0))
        assertEquals(0xffff625b.toInt(), settings.color(19))
        assertEquals(0xffffd45a.toInt(), settings.color(20))
        assertEquals(0xffffd45a.toInt(), settings.color(50))
        assertEquals(0xffffffff.toInt(), settings.color(51))
        assertEquals(0xffffffff.toInt(), settings.color(100))
        assertEquals(BatteryNotificationSettings.Band.HIGH, settings.band(51))
        assertEquals(BatteryNotificationSettings.Band.MEDIUM, settings.band(50))
    }
}
