package com.alforjadigital.ultimatephone.core.designsystem

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animate
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** What letting go of the call slider does. */
enum class SlideOutcome { Answer, Decline, None }

/** How far the handle must be from the centre (0) towards an end (1) to count; less than this and it goes back. */
const val SLIDE_COMMIT = 0.68f

/** The result of letting go at [fraction]: -1 is the left end (decline), 0 the centre, 1 the right end (answer). */
fun slideOutcome(fraction: Float): SlideOutcome = when {
    fraction >= SLIDE_COMMIT -> SlideOutcome.Answer
    fraction <= -SLIDE_COMMIT -> SlideOutcome.Decline
    else -> SlideOutcome.None
}

/**
 * Answer or decline with one drag: the handle starts in the centre, right is answer (green) and left is decline (red). Let go
 * before [SLIDE_COMMIT] and it returns, so a touch by accident does nothing. A gesture the system interrupts never counts.
 *
 * The sides do not swap in right-to-left languages. The arrow keys do the same as the drag, and [declineLabel] and
 * [answerLabel] are also actions for accessibility services; with a screen reader on, prefer [CallAnswerBar].
 *
 * @param description what the handle is and how to use it, for accessibility services.
 */
@Composable
fun CallSlider(
    declineLabel: String,
    answerLabel: String,
    description: String,
    onDecline: () -> Unit,
    onAnswer: () -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 92.dp
) {
    val colors = callColors()
    val scheme = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val settleSpec = motionSpatialSpec<Float>()
    val answer by rememberUpdatedState(onAnswer)
    val decline by rememberUpdatedState(onDecline)
    val handle = height - HandleInset * 2

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        BoxWithConstraints(modifier = modifier.widthIn(max = SliderMaxWidth).fillMaxWidth().height(height), contentAlignment = Alignment.Center) {
            val travel = with(LocalDensity.current) { ((maxWidth - handle) / 2 - HandleInset).toPx() }.coerceAtLeast(1f)
            var fraction by remember { mutableFloatStateOf(0f) }
            var done by remember { mutableStateOf(false) }
            var settling by remember { mutableStateOf<Job?>(null) }

            fun settle(target: Float, thenReturn: Boolean = false) {
                settling?.cancel()
                settling = scope.launch {
                    animate(fraction, target, animationSpec = settleSpec) { value, _ -> fraction = value.coerceIn(-1f, 1f) }
                    if (thenReturn) {
                        // The call normally takes this control off the screen. If it did not go through, offer it again.
                        delay(RETRY_MS)
                        done = false
                        animate(fraction, 0f, animationSpec = settleSpec) { value, _ -> fraction = value.coerceIn(-1f, 1f) }
                    }
                }
            }

            fun release(outcome: SlideOutcome) {
                if (done) return
                when (outcome) {
                    SlideOutcome.None -> settle(0f)
                    SlideOutcome.Answer -> {
                        done = true
                        settle(1f, thenReturn = true)
                        answer()
                    }
                    SlideOutcome.Decline -> {
                        done = true
                        settle(-1f, thenReturn = true)
                        decline()
                    }
                }
            }

            val outcome = slideOutcome(fraction)
            val side = when {
                fraction > SIDE_THRESHOLD -> SlideOutcome.Answer
                fraction < -SIDE_THRESHOLD -> SlideOutcome.Decline
                else -> SlideOutcome.None
            }
            val track by animateColorAsState(
                when (side) {
                    SlideOutcome.Answer -> colors.answerSoft
                    SlideOutcome.Decline -> colors.declineSoft
                    SlideOutcome.None -> callTrayColor()
                },
                motionEffectsSpec(),
                label = "sliderTrack"
            )
            val handleColor by animateColorAsState(
                when (outcome) {
                    SlideOutcome.Answer -> colors.answer
                    SlideOutcome.Decline -> colors.decline
                    SlideOutcome.None -> if (isDarkSurface()) scheme.onSurface else scheme.surfaceContainerLowest
                },
                motionEffectsSpec(),
                label = "sliderHandle"
            )
            // At rest the handle is light in both themes, so its icon uses the light call colours.
            val onLight = callColorsFor(dark = false)
            val iconColor = when (outcome) {
                SlideOutcome.Answer -> colors.onAnswer
                SlideOutcome.Decline -> colors.onDecline
                SlideOutcome.None -> if (side == SlideOutcome.Decline) onLight.decline else onLight.answer
            }

            Box(modifier = Modifier.fillMaxSize().background(track, CircleShape))
            Row(
                modifier = Modifier.fillMaxSize().padding(horizontal = Spacing.Medium).graphicsLayer {
                    // The words leave as the handle moves over them.
                    alpha = (1f - abs(fraction) / LABEL_FADE).coerceIn(0f, 1f)
                }.clearAndSetSemantics {},
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(Modifier.weight(1f), Arrangement.spacedBy(LabelGap, Alignment.Start), Alignment.CenterVertically) {
                    Icon(Icons.Filled.CallEnd, contentDescription = null, tint = colors.decline, modifier = Modifier.size(LabelIcon))
                    SliderLabel(declineLabel)
                }
                Spacer(Modifier.width(handle))
                Row(Modifier.weight(1f), Arrangement.spacedBy(LabelGap, Alignment.End), Alignment.CenterVertically) {
                    SliderLabel(answerLabel, Modifier.weight(1f, fill = false))
                    Icon(Icons.Filled.Call, contentDescription = null, tint = colors.answer, modifier = Modifier.size(LabelIcon))
                }
            }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .offset { IntOffset((fraction * travel).roundToInt(), 0) }
                    .size(handle)
                    .onKeyEvent { event ->
                        val chosen = when (event.key) {
                            Key.DirectionRight -> SlideOutcome.Answer
                            Key.DirectionLeft -> SlideOutcome.Decline
                            else -> null
                        }
                        if (chosen != null && event.type == KeyEventType.KeyDown) release(chosen)
                        chosen != null
                    }
                    .focusable()
                    .pointerInput(travel) {
                        detectHorizontalDragGestures(
                            onDragStart = { if (!done) settling?.cancel() },
                            onDragEnd = { release(slideOutcome(fraction)) },
                            onDragCancel = { release(SlideOutcome.None) }
                        ) { change, delta ->
                            change.consume()
                            if (!done) {
                                val before = slideOutcome(fraction)
                                fraction = (fraction + delta / travel).coerceIn(-1f, 1f)
                                val now = slideOutcome(fraction)
                                if (now != before) {
                                    haptics.performHapticFeedback(
                                        if (now == SlideOutcome.None) HapticFeedbackType.SegmentTick else HapticFeedbackType.GestureThresholdActivate
                                    )
                                }
                            }
                        }
                    }
                    .semantics {
                        contentDescription = description
                        customActions = listOf(
                            CustomAccessibilityAction(answerLabel) {
                                release(SlideOutcome.Answer)
                                true
                            },
                            CustomAccessibilityAction(declineLabel) {
                                release(SlideOutcome.Decline)
                                true
                            }
                        )
                    }
                    .shadow(HandleShadow, CircleShape)
                    .background(handleColor, CircleShape)
            ) {
                // The handset turns face down on the way to "decline".
                Icon(
                    Icons.Filled.Call,
                    contentDescription = null,
                    tint = iconColor,
                    modifier = Modifier.size(HandleIcon).graphicsLayer {
                        rotationZ = (-fraction / SLIDE_COMMIT).coerceIn(0f, 1f) * HANG_UP_DEGREES
                    }
                )
            }
        }
    }
}

@Composable
private fun SliderLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier
    )
}

private val SliderMaxWidth = 400.dp
private val HandleInset = 8.dp
private val HandleIcon = 34.dp
private val HandleShadow = 2.dp
private val LabelIcon = 22.dp
private val LabelGap = 6.dp
private const val SIDE_THRESHOLD = 0.16f
private const val LABEL_FADE = 0.45f
private const val HANG_UP_DEGREES = 135f
private const val RETRY_MS = 2000L
