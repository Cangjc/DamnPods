package moe.chenxy.hyperpods.utils

import moe.chenxy.hyperpods.pods.EarDetectionStatus

/**
 * Phone-side rule for when removal should pause playback. The headset only
 * reports raw wear values; it never receives this policy.
 */
enum class WearDetectionMode(val wireValue: String) {
    SINGLE_EAR("single"),
    BOTH_EARS("both");

    val selectedIndex: Int
        get() = when (this) {
            SINGLE_EAR -> 0
            BOTH_EARS -> 1
        }

    fun isReady(left: Byte, right: Byte): Boolean {
        val leftInEar = left == EarDetectionStatus.IN_EAR
        val rightInEar = right == EarDetectionStatus.IN_EAR
        if (this == BOTH_EARS) return leftInEar || rightInEar
        return if (isInCase(left) || isInCase(right)) {
            leftInEar || rightInEar
        } else {
            leftInEar && rightInEar
        }
    }

    companion object {
        const val EXTRA = "wear_detection_mode"

        fun fromWire(value: String?): WearDetectionMode? =
            entries.firstOrNull { it.wireValue == value }

        fun fromSelectedIndex(index: Int): WearDetectionMode? =
            entries.firstOrNull { it.selectedIndex == index }

        private fun isInCase(status: Byte): Boolean =
            status == EarDetectionStatus.IN_CASE || status == 0x3.toByte()
    }
}
