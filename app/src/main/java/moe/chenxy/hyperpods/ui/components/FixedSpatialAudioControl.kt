package moe.chenxy.hyperpods.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import moe.chenxy.hyperpods.R
import moe.chenxy.hyperpods.utils.FixedSpatialAudioController
import moe.chenxy.hyperpods.utils.FixedSpatialAudioError
import moe.chenxy.hyperpods.utils.FixedSpatialAudioState
import moe.chenxy.hyperpods.utils.FixedSpatialAudioUiState
import top.yukonga.miuix.kmp.extra.SuperSwitch

@Composable
fun FixedSpatialAudioControl(
    controller: FixedSpatialAudioController,
    modifier: Modifier = Modifier,
) {
    val state by controller.state.collectAsState()
    val summary = if (state.busy) {
        R.string.spatial_audio_busy
    } else {
        state.error?.messageRes() ?: state.state.summaryRes()
    }
    Column(modifier) {
        SuperSwitch(
            title = stringResource(R.string.spatial_audio_title),
            summary = stringResource(summary),
            checked = state.state == FixedSpatialAudioState.ON_FIXED,
            enabled = !state.busy &&
                (state.state == FixedSpatialAudioState.OFF ||
                    state.state == FixedSpatialAudioState.ON_FIXED),
            onCheckedChange = { checked ->
                if (checked) controller.requestEnable() else controller.requestDisable()
            },
        )
        if (!state.busy && state.needsRetry()) {
            DashboardLink(
                title = stringResource(R.string.spatial_audio_retry),
                onClick = controller::requestProbe,
            )
        }
    }
}

private fun FixedSpatialAudioUiState.needsRetry(): Boolean =
    error != null ||
        state == FixedSpatialAudioState.OTHER_MODE ||
        state == FixedSpatialAudioState.UNAVAILABLE

private fun FixedSpatialAudioState.summaryRes(): Int = when (this) {
    FixedSpatialAudioState.UNKNOWN -> R.string.spatial_audio_unknown
    FixedSpatialAudioState.OFF -> R.string.spatial_audio_off
    FixedSpatialAudioState.ON_FIXED -> R.string.spatial_audio_on
    FixedSpatialAudioState.OTHER_MODE -> R.string.spatial_audio_other
    FixedSpatialAudioState.UNAVAILABLE -> R.string.spatial_audio_unavailable
}

private fun FixedSpatialAudioError.messageRes(): Int = when (this) {
    FixedSpatialAudioError.ROOT_ACCESS -> R.string.spatial_audio_error_root
    FixedSpatialAudioError.TIMEOUT -> R.string.spatial_audio_error_timeout
    FixedSpatialAudioError.UNSUPPORTED -> R.string.spatial_audio_error_unsupported
    FixedSpatialAudioError.UNAVAILABLE -> R.string.spatial_audio_error_unavailable
    FixedSpatialAudioError.FAILED -> R.string.spatial_audio_error_failed
    FixedSpatialAudioError.MISMATCH -> R.string.spatial_audio_error_mismatch
    FixedSpatialAudioError.PARSE -> R.string.spatial_audio_error_parse
    FixedSpatialAudioError.ROUTE_UNAVAILABLE -> R.string.spatial_audio_error_route
}
