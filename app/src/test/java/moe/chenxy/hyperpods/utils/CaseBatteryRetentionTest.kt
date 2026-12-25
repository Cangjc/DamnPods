package moe.chenxy.hyperpods.utils

import moe.chenxy.hyperpods.pods.BatteryStatus
import moe.chenxy.hyperpods.utils.data.PodBatteryParams
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class CaseBatteryRetentionTest {
    private fun battery(
        level: Int,
        status: Int = BatteryStatus.NOT_CHARGING,
        connected: Boolean = true,
    ) = PodBatteryParams(
        battery = level,
        isCharging = false,
        isConnected = connected,
        rawStatus = status,
        isInCase = false,
    )

    @Test fun freshCaseTracksOnlyReportedReadings() {
        assertEquals(0, CaseBatteryRetention.freshLevel(battery(0), "connected"))
        assertEquals(100, CaseBatteryRetention.freshLevel(battery(100), "connected"))
        assertNull(CaseBatteryRetention.freshLevel(null, "connected"))
        assertNull(CaseBatteryRetention.freshLevel(battery(55, BatteryStatus.NEED_AGAIN), "connected"))
        assertNull(CaseBatteryRetention.freshLevel(battery(55), "failed"))
        assertNull(CaseBatteryRetention.freshLevel(battery(55, connected = false), "connected"))
        assertNull(CaseBatteryRetention.freshLevel(battery(101), "connected"))
    }

    @Test fun extraRequiresPresenceAndValidRange() {
        assertEquals(0, CaseBatteryRetention.readExtra(true, 0))
        assertEquals(100, CaseBatteryRetention.readExtra(true, 100))
        assertNull(CaseBatteryRetention.readExtra(false, 42))
        assertNull(CaseBatteryRetention.readExtra(true, -1))
        assertNull(CaseBatteryRetention.readExtra(true, 101))
    }

    @Test fun retainedStateRequiresValidSnapshotAndMissingFreshData() {
        val fresh = battery(42)
        val disconnected = battery(12, BatteryStatus.DISCONNECTED, connected = false)

        assertFalse(CaseBatteryRetention.isRetained(fresh, 42, "connected"))
        assertTrue(CaseBatteryRetention.isRetained(disconnected, 0, "connected"))
        assertTrue(CaseBatteryRetention.isRetained(null, 100, "connected"))
        assertFalse(CaseBatteryRetention.isRetained(disconnected, null, "connected"))
        assertFalse(CaseBatteryRetention.isRetained(disconnected, -1, "connected"))
        assertFalse(CaseBatteryRetention.isRetained(disconnected, 101, "connected"))
    }

    @Test fun displayedCasePrefersFreshThenRetainedValue() {
        val fresh = battery(42)
        val disconnected = battery(12, BatteryStatus.DISCONNECTED, connected = false)
        val retained = CaseBatteryRetention.displayedCase(disconnected, 0, "connected")

        assertSame(fresh, CaseBatteryRetention.displayedCase(fresh, 88, "connected"))
        assertEquals(PodBatteryParams(0, false, true, 0, false), retained)
        assertEquals(100, CaseBatteryRetention.displayedCase(disconnected, 100, "connected")!!.battery)
        assertSame(disconnected, CaseBatteryRetention.displayedCase(disconnected, null, "connected"))
        assertSame(disconnected, CaseBatteryRetention.displayedCase(disconnected, 101, "connected"))
    }
}
