package moe.chenxy.hyperpods.utils

import android.content.Intent
import moe.chenxy.hyperpods.utils.data.PodBatteryParams

/**
 * Session-scoped last known charging-case level.
 *
 * Only the numeric level is kept. A retained level is presented as an ordinary battery value and
 * must never be used for charging state, reminders, notifications, or system integration.
 */
object CaseBatteryRetention {
    const val EXTRA_LEVEL = "case_cached_battery"

    fun freshLevel(case: PodBatteryParams?, connection: String? = null): Int? =
        case?.takeIf { StatusFreshness.battery(it, 1L, connection) == StatusFreshness.State.REPORTED }
            ?.battery

    fun readExtra(intent: Intent): Int? =
        readExtra(intent.hasExtra(EXTRA_LEVEL), intent.getIntExtra(EXTRA_LEVEL, -1))

    fun readExtra(present: Boolean, value: Int): Int? =
        if (present && value in 0..100) value else null

    fun isRetained(case: PodBatteryParams?, retainedLevel: Int?, connection: String? = null): Boolean =
        retainedLevel in 0..100 && freshLevel(case, connection) == null

    fun displayedCase(case: PodBatteryParams?, retainedLevel: Int?, connection: String? = null): PodBatteryParams? {
        if (StatusFreshness.battery(case, 1L, connection) == StatusFreshness.State.REPORTED) return case
        val level = retainedLevel?.takeIf { it in 0..100 } ?: return case
        return PodBatteryParams(
            battery = level,
            isCharging = false,
            isConnected = true,
            rawStatus = 0,
            isInCase = false,
        )
    }
}
