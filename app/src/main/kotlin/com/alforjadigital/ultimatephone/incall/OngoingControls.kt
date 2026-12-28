package com.alforjadigital.ultimatephone.incall

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CallMerge
import androidx.compose.material.icons.automirrored.filled.CallSplit
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Dialpad
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.Headset
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PhoneInTalk
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.alforjadigital.ultimatephone.R
import com.alforjadigital.ultimatephone.core.designsystem.CallButtonKind
import com.alforjadigital.ultimatephone.core.designsystem.CallPillButton
import com.alforjadigital.ultimatephone.core.designsystem.CallSelector
import com.alforjadigital.ultimatephone.core.designsystem.CallSelectorOption
import com.alforjadigital.ultimatephone.core.designsystem.CallTile
import com.alforjadigital.ultimatephone.core.designsystem.CallTray
import com.alforjadigital.ultimatephone.core.designsystem.Spacing
import com.alforjadigital.ultimatephone.core.telecom.AudioRoute
import com.alforjadigital.ultimatephone.core.telecom.CallInfo
import com.alforjadigital.ultimatephone.core.telecom.CallStatus
import com.alforjadigital.ultimatephone.recording.RecordingUi

private val TRAY_MAX_WIDTH = 480.dp
private val EXTRA_HEIGHT = 56.dp
private const val TILES_PER_ROW = 4

/** With large text the tiles go two by two, so their words are not cut. */
private const val WIDE_TILES_FONT_SCALE = 1.3f
private const val WIDE_TILES_PER_ROW = 2

/**
 * The places the sound can go, in a fixed order so they do not jump around. The current one is always there; until the system
 * says what there is, earpiece and speaker are offered. A single place is no choice: the list is then empty.
 */
internal fun audioChoices(available: Set<AudioRoute>, current: AudioRoute): List<AudioRoute> {
    val routes = available.ifEmpty { setOf(AudioRoute.EARPIECE, AudioRoute.SPEAKER) } + current
    return AUDIO_ORDER.filter { it in routes }.takeIf { it.size > 1 }.orEmpty()
}

private val AUDIO_ORDER = listOf(AudioRoute.EARPIECE, AudioRoute.WIRED_HEADSET, AudioRoute.SPEAKER, AudioRoute.BLUETOOTH)

/** One control of the tray. */
private class CallAction(val content: @Composable RowScope.(Modifier) -> Unit)

/**
 * The controls of an ongoing call in one tray: where the sound goes, the four usual actions, the rest under "More", and a wide
 * red button to hang up. Hanging up is a tap and not a drag on purpose: it is what people are in a hurry to do.
 */
@Composable
internal fun OngoingControls(
    modifier: Modifier,
    layout: CallLayout,
    call: CallInfo,
    hasOtherCall: Boolean,
    muted: Boolean,
    route: AudioRoute,
    availableRoutes: Set<AudioRoute>,
    keypadShown: Boolean,
    onMute: () -> Unit,
    onKeypad: () -> Unit,
    onRoute: (AudioRoute) -> Unit,
    onHold: () -> Unit,
    onAddCall: () -> Unit,
    onMerge: () -> Unit,
    recording: RecordingUi,
    onRecord: () -> Unit,
    onHangup: () -> Unit
) {
    var more by rememberSaveable { mutableStateOf(false) }
    val holding = call.status == CallStatus.HOLDING
    val on = stringResource(R.string.incall_state_on)
    val off = stringResource(R.string.incall_state_off)

    fun toggle(icon: ImageVector, label: Int, checked: Boolean, onClick: () -> Unit) = CallAction { tile ->
        CallTile(icon, stringResource(label), onClick, tile, checked = checked, stateDescription = if (checked) on else off, height = layout.tileHeight)
    }

    // Hold and merge only appear when they can do something.
    val main = buildList {
        add(toggle(if (muted) Icons.Filled.MicOff else Icons.Filled.Mic, R.string.incall_mute, muted, onMute))
        add(toggle(Icons.Filled.Dialpad, R.string.incall_keypad, keypadShown, onKeypad))
        if (call.canHold || holding) {
            add(toggle(if (holding) Icons.Filled.PlayArrow else Icons.Filled.Pause, R.string.incall_hold, holding, onHold))
        }
        add(toggle(Icons.Filled.MoreHoriz, R.string.incall_more, more) { more = !more })
    }
    val extra = buildList {
        add(
            CallAction { tile ->
                CallTile(Icons.Filled.PersonAdd, stringResource(R.string.incall_add_call), onAddCall, tile, inline = true, height = EXTRA_HEIGHT)
            }
        )
        if (recording.available || recording.isBusy) add(CallAction { tile -> RecordTile(recording, onRecord, tile) })
    }
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) {
        CallTray(modifier = Modifier.widthIn(max = TRAY_MAX_WIDTH)) {
            // The controls give way (and scroll) before the hang-up button does.
            Column(
                modifier = Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(Spacing.Small)
            ) {
                AudioSelector(audioChoices(availableRoutes, route), route, onRoute)
                val large = LocalDensity.current.fontScale > WIDE_TILES_FONT_SCALE
                TileRows(main, if (large) WIDE_TILES_PER_ROW else TILES_PER_ROW)
                if (more) TileRows(extra, if (large) 1 else WIDE_TILES_PER_ROW)
                // With two calls, joining them is what this moment is about, so it does not hide under "More".
                if (hasOtherCall || call.canMerge || call.isConference) {
                    CallTile(
                        icon = if (call.isConference) Icons.AutoMirrored.Filled.CallSplit else Icons.AutoMirrored.Filled.CallMerge,
                        label = stringResource(R.string.incall_merge),
                        onClick = onMerge,
                        checked = call.isConference,
                        stateDescription = if (call.isConference) on else off,
                        enabled = hasOtherCall || call.canMerge,
                        inline = true,
                        height = EXTRA_HEIGHT,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
            CallPillButton(
                kind = CallButtonKind.End,
                label = stringResource(R.string.incall_end_call),
                onClick = onHangup,
                modifier = Modifier.fillMaxWidth(),
                height = layout.hangupHeight
            )
        }
    }
}

@Composable
private fun TileRows(actions: List<CallAction>, perRow: Int) {
    actions.chunked(perRow).forEach { rowActions ->
        Row(modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(Spacing.Small)) {
            rowActions.forEach { action -> action.content(this, Modifier.weight(1f).fillMaxHeight()) }
            // A short last row keeps the width of the tiles above it; a row on its own is spread out.
            if (actions.size > perRow) repeat(perRow - rowActions.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

/** Record / Stop. The label already says what a touch does, so it is not an on/off switch; it looks "on" while recording. */
@Composable
private fun RecordTile(ui: RecordingUi, onClick: () -> Unit, modifier: Modifier) {
    val recording = ui.isRecording
    CallTile(
        icon = Icons.Filled.FiberManualRecord,
        label = stringResource(if (recording) R.string.recording_stop_description else R.string.recording_record),
        onClick = onClick,
        active = recording,
        enabled = recording || !ui.isBusy,
        inline = true,
        height = EXTRA_HEIGHT,
        modifier = modifier
    )
}

/** Phone, speaker, Bluetooth or headset, all in sight: one tap instead of a menu. */
@Composable
private fun AudioSelector(choices: List<AudioRoute>, route: AudioRoute, onRoute: (AudioRoute) -> Unit) {
    if (choices.isEmpty()) return
    CallSelector(
        title = stringResource(R.string.incall_audio),
        options = choices.map { CallSelectorOption(it, stringResource(routeName(it)), routeIcon(it)) },
        selected = route,
        onSelected = { if (it != route) onRoute(it) }
    )
}

private fun routeIcon(route: AudioRoute): ImageVector = when (route) {
    AudioRoute.EARPIECE -> Icons.Filled.PhoneInTalk
    AudioRoute.SPEAKER -> Icons.AutoMirrored.Filled.VolumeUp
    AudioRoute.BLUETOOTH -> Icons.Filled.Bluetooth
    AudioRoute.WIRED_HEADSET -> Icons.Filled.Headset
}

private fun routeName(route: AudioRoute): Int = when (route) {
    AudioRoute.EARPIECE -> R.string.incall_route_earpiece
    AudioRoute.SPEAKER -> R.string.incall_route_speaker
    AudioRoute.BLUETOOTH -> R.string.incall_route_bluetooth
    AudioRoute.WIRED_HEADSET -> R.string.incall_route_headset
}
