package com.alforjadigital.ultimatephone.incall

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.SimCard
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.alforjadigital.ultimatephone.R
import com.alforjadigital.ultimatephone.core.designsystem.AvatarStyled
import com.alforjadigital.ultimatephone.core.designsystem.BrandBackground
import com.alforjadigital.ultimatephone.core.designsystem.CallButtonKind
import com.alforjadigital.ultimatephone.core.designsystem.CallPillButton
import com.alforjadigital.ultimatephone.core.designsystem.PulsingRing
import com.alforjadigital.ultimatephone.core.designsystem.Spacing
import com.alforjadigital.ultimatephone.core.designsystem.StatusChip
import com.alforjadigital.ultimatephone.core.designsystem.motionEffectsSpec
import com.alforjadigital.ultimatephone.core.designsystem.motionSpatialSpec
import com.alforjadigital.ultimatephone.core.designsystem.tabularFigures
import com.alforjadigital.ultimatephone.core.telecom.CallDurationFormatter
import com.alforjadigital.ultimatephone.core.telecom.CallInfo
import com.alforjadigital.ultimatephone.core.telecom.CallStatus
import com.alforjadigital.ultimatephone.core.telecom.SimAccount
import com.alforjadigital.ultimatephone.feature.data.businessCategoryLabel
import com.alforjadigital.ultimatephone.feature.data.businessIcon
import com.alforjadigital.ultimatephone.feature.spam.CallSpamPanel
import com.alforjadigital.ultimatephone.feature.spam.CallSpamUi
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

private const val ENDED_DELAY_MS = 1500L
private const val MILLIS_PER_SECOND = 1000L
private val DIAL_KEYS = listOf("123", "456", "789", "*0#")

/** Below this height the screen switches to smaller avatar and controls. */
private val COMPACT_HEIGHT = 600.dp
private val MIN_TOUCH_TARGET = 56.dp
private val KEY_HEIGHT = 60.dp
private val KEYPAD_MAX_WIDTH = 320.dp
private val KEY_PRESSED_CORNER = 18.dp
private val HANGUP_MAX_WIDTH = 360.dp

/** What the layout needs to know about the space it has. */
internal data class CallLayout(val landscape: Boolean, val compact: Boolean) {
    val avatarSize: Dp get() = if (compact) 72.dp else 168.dp
    val tileHeight: Dp get() = if (compact) 64.dp else 80.dp
    val answerHeight: Dp get() = if (compact) 76.dp else 92.dp
    val hangupHeight: Dp get() = if (compact) 60.dp else 72.dp
}

@Composable
fun InCallScreen(viewModel: InCallViewModel, slideToAnswer: Boolean, onAddCall: () -> Unit, onFinished: () -> Unit, onWhyFlagged: (String) -> Unit = {}) {
    val calls by viewModel.calls.collectAsStateWithLifecycle()
    val audio by viewModel.audio.collectAsStateWithLifecycle()
    val spam by viewModel.spam.collectAsStateWithLifecycle()
    val recording by viewModel.recordingUi.collectAsStateWithLifecycle()
    val dtmfDigits by viewModel.dtmfDigits.collectAsStateWithLifecycle()
    var showKeypad by rememberSaveable { mutableStateOf(false) }

    // Once nothing is left, show "call ended" for a moment and close.
    LaunchedEffect(calls.isEmpty()) {
        if (calls.isEmpty()) {
            delay(ENDED_DELAY_MS)
            onFinished()
        }
    }

    val primary = calls.firstOrNull { it.status == CallStatus.RINGING } ?: calls.firstOrNull { it.status != CallStatus.HOLDING } ?: calls.firstOrNull()
    val other = calls.firstOrNull { it.id != primary?.id }

    // Full screen, also over the lock screen: keep every control clear of the status bar, the cutout and the gesture bar.
    BrandBackground(modifier = Modifier.fillMaxSize()) {
        Box(modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            if (primary == null) {
                CallEnded(modifier = Modifier.align(Alignment.Center))
            } else {
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val layout = CallLayout(landscape = maxWidth > maxHeight, compact = maxHeight < COMPACT_HEIGHT)
                    val info: @Composable (Modifier) -> Unit = { modifier ->
                        InfoPane(
                            modifier = modifier,
                            call = primary,
                            other = other,
                            spam = spam[primary.id] ?: CallSpamUi(),
                            layout = layout,
                            showKeypad = showKeypad && primary.status != CallStatus.RINGING,
                            onSwap = viewModel::swap,
                            onNotSpam = { viewModel.notSpam(primary) },
                            onMarkSpam = { viewModel.markSpam(primary) },
                            onWhyFlagged = primary.number?.let { number -> { onWhyFlagged(number) } },
                            dtmfDigits = dtmfDigits[primary.id].orEmpty(),
                            onDtmfDown = { viewModel.dtmfDown(primary, it) },
                            onDtmfUp = { viewModel.dtmfUp(primary) },
                            onPostDial = { send -> viewModel.continuePostDial(primary, send) },
                            recordingStatus = {
                                RecordingStatus(recording, viewModel::stopRecording, viewModel::dismissMicWarning, viewModel::dismissRecordingFailure)
                            }
                        )
                    }
                    val controls: @Composable (Modifier) -> Unit = { modifier ->
                        if (primary.status == CallStatus.SELECT_SIM) {
                            SimChoiceControls(
                                modifier = modifier,
                                call = primary,
                                onSelect = { sim, remember -> viewModel.selectSim(primary, sim, remember) },
                                onCancel = { viewModel.hangup(primary) }
                            )
                        } else if (primary.status == CallStatus.RINGING) {
                            // Keyed by the call: a slider left at one end must not carry over to the next caller.
                            key(primary.id) {
                                RingingControls(
                                    layout = layout,
                                    modifier = modifier,
                                    slideToAnswer = slideToAnswer,
                                    activeCall = calls.firstOrNull { it.id != primary.id && it.status != CallStatus.HOLDING }?.title,
                                    canMessage = primary.canRespondViaText,
                                    onAnswer = { viewModel.answer(primary) },
                                    onEndAndAnswer = { viewModel.endAndAnswer(primary) },
                                    onReject = { viewModel.reject(primary) },
                                    onRejectWithMessage = { message -> viewModel.rejectWithMessage(primary, message) }
                                )
                            }
                        } else {
                            OngoingControls(
                                modifier = modifier,
                                layout = layout,
                                call = primary,
                                hasOtherCall = other != null,
                                muted = audio.muted,
                                route = audio.route,
                                availableRoutes = audio.available,
                                keypadShown = showKeypad,
                                onMute = viewModel::toggleMute,
                                onKeypad = { showKeypad = !showKeypad },
                                onRoute = viewModel::setRoute,
                                onHold = { viewModel.toggleHold(primary) },
                                onAddCall = onAddCall,
                                onMerge = viewModel::merge,
                                recording = recording,
                                onRecord = { viewModel.toggleRecording(primary) },
                                onHangup = { viewModel.hangup(primary) }
                            )
                        }
                    }
                    if (layout.landscape) {
                        Row(modifier = Modifier.fillMaxSize().padding(horizontal = Spacing.Medium)) {
                            info(Modifier.weight(1f).fillMaxHeight())
                            Spacer(Modifier.width(Spacing.Medium))
                            controls(Modifier.weight(1f).fillMaxHeight())
                        }
                    } else {
                        Column(modifier = Modifier.fillMaxSize().padding(horizontal = Spacing.Medium)) {
                            info(Modifier.weight(1f).fillMaxWidth())
                            controls(Modifier.fillMaxWidth().padding(bottom = Spacing.Medium))
                        }
                    }
                }
            }
        }
    }
}

/** "Call ended": the end icon in a tonal circle and the words, announced politely. */
@Composable
private fun CallEnded(modifier: Modifier) {
    Column(
        modifier = modifier.padding(Spacing.Large).semantics { liveRegion = LiveRegionMode.Polite },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.Medium)
    ) {
        Box(
            modifier = Modifier.size(88.dp).background(MaterialTheme.colorScheme.secondaryContainer, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Filled.CallEnd, contentDescription = null, tint = MaterialTheme.colorScheme.onSecondaryContainer, modifier = Modifier.size(44.dp))
        }
        Text(stringResource(R.string.incall_call_ended), style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
    }
}

/** Who is calling, the state and the spam verdict. It scrolls when the space (or the text) does not fit. */
@Composable
private fun InfoPane(
    modifier: Modifier,
    call: CallInfo,
    other: CallInfo?,
    spam: CallSpamUi,
    layout: CallLayout,
    showKeypad: Boolean,
    onSwap: () -> Unit,
    onNotSpam: () -> Unit,
    onMarkSpam: () -> Unit,
    onWhyFlagged: (() -> Unit)?,
    dtmfDigits: String,
    onDtmfDown: (Char) -> Unit,
    onDtmfUp: () -> Unit,
    onPostDial: (Boolean) -> Unit,
    recordingStatus: @Composable () -> Unit
) {
    val scroll = rememberScrollState()
    var keypadTop by remember { mutableIntStateOf(0) }
    // Where the keypad does not fit, as on its side or with large text, the digits stay put above what scrolls.
    val pinDigits = showKeypad && scroll.maxValue in 1 until Int.MAX_VALUE
    LaunchedEffect(pinDigits) { if (pinDigits) scroll.scrollTo(keypadTop) }
    Column(modifier = modifier.padding(top = Spacing.Small), horizontalAlignment = Alignment.CenterHorizontally) {
        if (pinDigits) TypedDigits(dtmfDigits)
        Column(modifier = Modifier.fillMaxWidth().verticalScroll(scroll), horizontalAlignment = Alignment.CenterHorizontally) {
            recordingStatus()
            if (other != null) OtherCallCard(other, onSwap = onSwap)
            CallHeader(call, layout, showAvatar = !showKeypad)
            call.postDialWait?.let { tones -> PostDialCard(tones, onPostDial) }
            CallSpamPanel(ui = spam, ringing = call.status == CallStatus.RINGING, onNotSpam = onNotSpam, onMarkSpam = onMarkSpam, onWhyFlagged = onWhyFlagged)
            if (showKeypad) {
                Spacer(Modifier.size(Spacing.Medium))
                Column(modifier = Modifier.onPlaced { keypadTop = it.positionInParent().y.roundToInt() }) {
                    if (!pinDigits) TypedDigits(dtmfDigits)
                    DtmfKeypad(onDown = onDtmfDown, onUp = onDtmfUp)
                }
            }
        }
    }
}

@Composable
private fun CallHeader(call: CallInfo, layout: CallLayout, showAvatar: Boolean) {
    val elapsed by produceState(0L, call.status, call.connectedAtMillis) {
        while (call.connectedAtMillis > 0 && (call.status == CallStatus.ACTIVE || call.status == CallStatus.HOLDING)) {
            value = (System.currentTimeMillis() - call.connectedAtMillis) / MILLIS_PER_SECOND
            delay(MILLIS_PER_SECOND)
        }
    }
    val ringing = call.status == CallStatus.RINGING
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(top = if (layout.compact) Spacing.Small else Spacing.Large)) {
        if (showAvatar) {
            // The ring pulses only while the phone rings (and never with reduced motion).
            PulsingRing(active = ringing, extent = if (layout.compact) 12.dp else 24.dp) {
                AvatarStyled(
                    name = call.title.takeIf { call.contactName != null },
                    size = layout.avatarSize,
                    business = call.isBusiness,
                    businessIcon = businessIcon(call.businessIcon)
                )
            }
        }
        // The name is the most important line: display size, up to three lines (large font sizes).
        Text(
            call.title,
            style = MaterialTheme.typography.displaySmall,
            textAlign = TextAlign.Center,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = Spacing.Small)
        )
        if (call.contactName != null && call.displayNumber.isNotEmpty()) {
            Text(
                call.displayNumber,
                style = MaterialTheme.typography.titleMedium.tabularFigures(),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = Spacing.XSmall)
            )
        }
        CallChips(call)
        val status = when (call.status) {
            CallStatus.RINGING -> stringResource(R.string.incall_incoming)
            CallStatus.SELECT_SIM -> stringResource(R.string.incall_choose_sim)
            CallStatus.DIALING, CallStatus.CONNECTING -> stringResource(R.string.incall_calling)
            CallStatus.ACTIVE -> CallDurationFormatter.format(elapsed)
            CallStatus.HOLDING -> stringResource(R.string.incall_on_hold, CallDurationFormatter.format(elapsed))
            CallStatus.DISCONNECTING, CallStatus.DISCONNECTED -> call.disconnectLabel ?: stringResource(R.string.incall_call_ended)
            CallStatus.OTHER -> ""
        }
        // Active and on-hold calls show a running duration: that must not be read out every second.
        val ticking = call.status == CallStatus.ACTIVE || call.status == CallStatus.HOLDING
        Text(
            status,
            style = MaterialTheme.typography.titleLarge.tabularFigures(),
            color = MaterialTheme.colorScheme.primary,
            textAlign = TextAlign.Center,
            // Ringing, calling and ended are announced by TalkBack as they change; the running duration is not live.
            modifier = Modifier.padding(top = Spacing.Small).semantics { if (!ticking) liveRegion = LiveRegionMode.Polite }
        )
        if (call.isConference) {
            Text(stringResource(R.string.incall_conference, call.participants), style = MaterialTheme.typography.labelLarge)
        }
    }
}

/** The secondary facts under the name: the business category and the SIM, as small chips. */
@Composable
private fun CallChips(call: CallInfo) {
    val sim = call.sim
    if (!call.isBusiness && sim == null) return
    Row(
        modifier = Modifier.padding(top = Spacing.Small),
        horizontalArrangement = Arrangement.spacedBy(Spacing.Small, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (call.isBusiness) {
            StatusChip(text = stringResource(businessCategoryLabel(call.businessCategory)), icon = businessIcon(call.businessIcon))
        }
        if (sim != null) {
            val label = if (sim.slot >= 0) stringResource(R.string.dialer_sim_slot, sim.slot + 1) else sim.label
            StatusChip(text = label, icon = Icons.Filled.SimCard)
        }
    }
}

/** The number had a wait (";"): the tones after it are sent only when the user says so, for example once a menu answers. */
@Composable
private fun PostDialCard(tones: String, onAnswer: (Boolean) -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(top = Spacing.Medium).semantics { liveRegion = LiveRegionMode.Polite },
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
    ) {
        Column(modifier = Modifier.padding(Spacing.Medium)) {
            Text(stringResource(R.string.incall_post_dial_title), style = MaterialTheme.typography.titleMedium)
            Text(tones, style = MaterialTheme.typography.headlineSmall.tabularFigures(), modifier = Modifier.padding(top = Spacing.XSmall))
            Row(modifier = Modifier.fillMaxWidth().padding(top = Spacing.Small), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = { onAnswer(false) }, modifier = Modifier.heightIn(min = MIN_TOUCH_TARGET)) {
                    Text(stringResource(R.string.incall_post_dial_skip))
                }
                Button(onClick = { onAnswer(true) }, modifier = Modifier.heightIn(min = MIN_TOUCH_TARGET)) {
                    Text(stringResource(R.string.incall_post_dial_send))
                }
            }
        }
    }
}

@Composable
private fun OtherCallCard(call: CallInfo, onSwap: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)
    ) {
        Row(
            modifier = Modifier.padding(start = Spacing.Medium, end = Spacing.XSmall),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = stringResource(if (call.status == CallStatus.RINGING) R.string.incall_waiting else R.string.incall_held, call.title),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.weight(1f).padding(vertical = Spacing.Small)
            )
            TextButton(onClick = onSwap, modifier = Modifier.heightIn(min = MIN_TOUCH_TARGET)) { Text(stringResource(R.string.incall_swap)) }
        }
    }
}

/**
 * The phone has several SIMs and none is the default for calls: one large button per SIM, an option to remember the choice
 * for the number, and a way out. The call is not placed until a SIM is picked.
 */
@Composable
private fun SimChoiceControls(modifier: Modifier, call: CallInfo, onSelect: (SimAccount, Boolean) -> Unit, onCancel: () -> Unit) {
    var rememberChoice by remember(call.id) { mutableStateOf(false) }
    Column(
        modifier = modifier.verticalScroll(rememberScrollState()).padding(vertical = Spacing.Medium),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.Small)
    ) {
        if (call.simChoices.isEmpty()) {
            Text(stringResource(R.string.incall_no_sim_choices), style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
        }
        call.simChoices.forEach { sim ->
            val slot = if (sim.slot >= 0) stringResource(R.string.dialer_sim_slot, sim.slot + 1) else null
            Button(
                onClick = { onSelect(sim, rememberChoice) },
                modifier = Modifier.fillMaxWidth().widthIn(max = HANGUP_MAX_WIDTH).heightIn(min = MIN_TOUCH_TARGET)
            ) {
                Icon(Icons.Filled.SimCard, contentDescription = null)
                Spacer(Modifier.width(Spacing.Small))
                Text(
                    text = listOfNotNull(slot, sim.label.takeIf { it.isNotBlank() && it != slot }).joinToString(" · "),
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (call.number != null && call.simChoices.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .heightIn(min = MIN_TOUCH_TARGET)
                    .toggleable(value = rememberChoice, role = Role.Checkbox, onValueChange = { rememberChoice = it }),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(checked = rememberChoice, onCheckedChange = null)
                Spacer(Modifier.width(Spacing.Small))
                Text(stringResource(R.string.incall_remember_sim), style = MaterialTheme.typography.bodyLarge)
            }
        }
        CallPillButton(
            kind = CallButtonKind.End,
            label = stringResource(R.string.incall_cancel_call),
            onClick = onCancel,
            modifier = Modifier.padding(top = Spacing.Medium).fillMaxWidth().widthIn(max = HANGUP_MAX_WIDTH)
        )
    }
}

/**
 * What has been typed on the keypad, in one line that stays at its newest end and can be dragged to see the start. The line is
 * there from the beginning, so the keys do not move under the finger with the first digit.
 */
@Composable
private fun TypedDigits(digits: String) {
    // Scrolling starts from the end: position 0 is the newest digit.
    val scroll = rememberScrollState()
    LaunchedEffect(digits) { scroll.scrollTo(0) }
    val spoken = digits.map { keyName(it) }.joinToString(" ")
    val description = stringResource(R.string.incall_typed_digits, spoken)
    Text(
        digits,
        style = MaterialTheme.typography.headlineMedium.tabularFigures(),
        textAlign = TextAlign.Center,
        maxLines = 1,
        softWrap = false,
        modifier = Modifier
            .widthIn(max = KEYPAD_MAX_WIDTH)
            .fillMaxWidth()
            .padding(bottom = Spacing.Small)
            // Read one by one and only when asked for: each key already says its name as it is pressed.
            .clearAndSetSemantics { if (digits.isNotEmpty()) contentDescription = description }
            .horizontalScroll(scroll, reverseScrolling = true)
    )
}

/** How a key is read aloud. */
@Composable
private fun keyName(char: Char): String = when (char) {
    '*' -> stringResource(R.string.incall_key_star)
    '#' -> stringResource(R.string.incall_key_pound)
    else -> char.toString()
}

@Composable
private fun DtmfKeypad(onDown: (Char) -> Unit, onUp: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.Small), modifier = Modifier.widthIn(max = KEYPAD_MAX_WIDTH).fillMaxWidth()) {
        DIAL_KEYS.forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.Small), modifier = Modifier.fillMaxWidth()) {
                row.forEach { char -> DtmfKey(char, onDown, onUp, Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun DtmfKey(char: Char, onDown: (Char) -> Unit, onUp: () -> Unit, modifier: Modifier) {
    val name = keyName(char)
    var pressed by remember { mutableStateOf(false) }
    val fill by animateColorAsState(
        targetValue = if (pressed) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHighest,
        animationSpec = motionEffectsSpec(),
        label = "dtmfFill"
    )
    val corner by animateDpAsState(if (pressed) KEY_PRESSED_CORNER else KEY_HEIGHT / 2, motionSpatialSpec(), label = "dtmfCorner")
    Surface(
        shape = RoundedCornerShape(corner.coerceAtLeast(0.dp)),
        color = fill,
        modifier = modifier.heightIn(min = KEY_HEIGHT).pointerInput(char) {
            detectTapGestures(onPress = {
                pressed = true
                onDown(char)
                tryAwaitRelease()
                pressed = false
                onUp()
            })
        }.semantics(mergeDescendants = true) {
            // The touch handler above cannot be reached by TalkBack; this gives it a button that sends the tone.
            role = Role.Button
            contentDescription = name
            onClick {
                onDown(char)
                onUp()
                true
            }
        }
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.heightIn(min = KEY_HEIGHT).clearAndSetSemantics {}) {
            Text(char.toString(), style = MaterialTheme.typography.headlineSmall)
        }
    }
}
