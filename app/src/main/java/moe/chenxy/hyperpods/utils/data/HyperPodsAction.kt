package moe.chenxy.hyperpods.utils.data

object HyperPodsAction {
    const val ACTION_PODS_UI_INIT = "com.cangjc.damnpods.action.ui_init"
    const val ACTION_PODS_CONNECTED = "com.cangjc.damnpods.action.pods_connected"
    const val ACTION_PODS_DISCONNECTED = "com.cangjc.damnpods.action.pods_disconnected"
    const val ACTION_PODS_BATTERY_CHANGED = "com.cangjc.damnpods.action.pods_battery_changed"

    const val ACTION_ANC_SELECT = "com.cangjc.damnpods.action.anc_select"
    const val ACTION_PODS_RENAME = "com.cangjc.damnpods.action.rename"
    const val ACTION_PODS_ANC_CHANGED = "com.cangjc.damnpods.action.pods_anc_select"
    const val ACTION_EAR_DETECTION_STATUS_CHANGED = "com.cangjc.damnpods.action.ear_detection_status_changed"
    @Deprecated("Use ACTION_PODS_SETTINGS_CHANGED instead")
    const val ACTION_EAR_DETECTION_SWITCH_CHANGED = "com.cangjc.damnpods.action.ear_detection_switch_changed"
    const val ACTION_GET_PODS_MAC = "com.cangjc.damnpods.action.get_pods_mac"
    const val ACTION_PODS_MAC_RECEIVED = "com.cangjc.damnpods.action.got_pods_mac"
    const val ACTION_PODS_SETTINGS_CHANGED = "com.cangjc.damnpods.action.preference_changed"
    const val ACTION_PODS_CUSTOM_EQ_CHANGED = "com.cangjc.damnpods.action.custom_eq_changed"
    const val ACTION_APP_SETTINGS_CHANGED = "com.cangjc.damnpods.action.app_settings_changed"
    const val ACTION_PODS_SETTINGS_STATE = "com.cangjc.damnpods.action.settings_state"
    const val ACTION_PODS_SETTING_RESULT = "com.cangjc.damnpods.action.setting_result"
    const val ACTION_PODS_DIAGNOSTICS = "com.cangjc.damnpods.action.diagnostics"
    const val ACTION_PODS_DIAGNOSTICS_RECORD = "com.cangjc.damnpods.action.diagnostics_record"
    const val ACTION_PODS_DIAGNOSTICS_EVENT = "com.cangjc.damnpods.action.diagnostics_event"
    const val ACTION_MODULE_STATUS_REQUEST = "com.cangjc.damnpods.action.module_status_request"
    const val ACTION_MODULE_STATUS = "com.cangjc.damnpods.action.module_status"
    const val ACTION_PODS_DIAGNOSTICS_REQUEST = "com.cangjc.damnpods.action.diagnostics_request"
    const val ACTION_PODS_STATUS_RETRY = "com.cangjc.damnpods.action.status_retry"
    const val ACTION_HEAD_TRACKING_COMMAND = "com.cangjc.damnpods.action.head_tracking_command"
    const val ACTION_HEAD_TRACKING_SAMPLE = "com.cangjc.damnpods.action.head_tracking_sample"
    const val ACTION_REQUEST_CONTROL_OWNERSHIP = "com.cangjc.damnpods.action.request_control_ownership"
    const val ACTION_PODS_STATUS_CHANGED = "com.cangjc.damnpods.action.pods_status_changed"
}
