package com.alforjadigital.ultimatephone.incall

import android.content.Context
import android.view.accessibility.AccessibilityManager
import android.view.accessibility.AccessibilityManager.TouchExplorationStateChangeListener
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Message
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import com.alforjadigital.ultimatephone.R
import com.alforjadigital.ultimatephone.core.designsystem.CallAnswerBar
import com.alforjadigital.ultimatephone.core.designsystem.CallSlider
import com.alforjadigital.ultimatephone.core.designsystem.Spacing

/** From this text size on, the words no longer fit beside the handle of the slider. */
private const val SLIDER_MAX_FONT_SCALE = 1.5f

/**
 * The slider asks for a drag and room for its words, so the buttons replace it with a screen reader (which takes over the
 * drags) and with very large text, whatever the setting says.
 */
internal fun useAnswerSlider(slideToAnswer: Boolean, touchExploration: Boolean, fontScale: Float): Boolean =
    slideToAnswer && !touchExploration && fontScale < SLIDER_MAX_FONT_SCALE

/** Whether a screen reader is exploring the screen by touch, kept up to date. */
@Composable
private fun rememberTouchExploration(): Boolean {
    val context = LocalContext.current
    val manager = remember(context) { context.getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager }
    var enabled by remember { mutableStateOf(manager.isTouchExplorationEnabled) }
    DisposableEffect(manager) {
        val listener = TouchExplorationStateChangeListener { enabled = it }
        manager.addTouchExplorationStateChangeListener(listener)
        onDispose { manager.removeTouchExplorationStateChangeListener(listener) }
    }
    return enabled
}

/**
 * Decline and answer, at the bottom where the thumb rests: one slider or two buttons. With a call already up ([activeCall]),
 * answering holds it and "End and answer" ends it first. "Decline with a message" appears when the network can text the caller.
 */
@Composable
internal fun RingingControls(
    layout: CallLayout,
    modifier: Modifier,
    slideToAnswer: Boolean,
    activeCall: String?,
    canMessage: Boolean,
    onAnswer: () -> Unit,
    onEndAndAnswer: () -> Unit,
    onReject: () -> Unit,
    onRejectWithMessage: (String) -> Unit
) {
    var choosingMessage by remember { mutableStateOf(false) }
    val slider = useAnswerSlider(slideToAnswer, rememberTouchExploration(), LocalDensity.current.fontScale)
    Column(
        modifier = modifier.padding(vertical = if (layout.compact) Spacing.Small else Spacing.Large),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.Small, Alignment.Bottom)
    ) {
        if (activeCall != null) {
            Text(
                stringResource(R.string.incall_answer_holds, activeCall),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            ExtraAction(Icons.Filled.CallEnd, stringResource(R.string.incall_end_and_answer), onEndAndAnswer)
        }
        if (canMessage) {
            ExtraAction(Icons.AutoMirrored.Filled.Message, stringResource(R.string.incall_decline_with_message)) { choosingMessage = true }
        }
        val decline = stringResource(R.string.incall_decline)
        val answer = stringResource(R.string.incall_answer)
        val place = Modifier.padding(top = Spacing.Small)
        if (slider) {
            CallSlider(decline, answer, stringResource(R.string.incall_slider_description), onReject, onAnswer, place, layout.answerHeight)
        } else {
            val answerLabel = if (activeCall != null) stringResource(R.string.incall_hold_and_answer) else answer
            CallAnswerBar(decline, answerLabel, onReject, onAnswer, place, layout.answerHeight)
        }
    }
    if (choosingMessage) {
        QuickResponseDialog(
            onDismiss = { choosingMessage = false },
            onSend = { message ->
                choosingMessage = false
                onRejectWithMessage(message)
            }
        )
    }
}

@Composable
private fun ExtraAction(icon: ImageVector, label: String, onClick: () -> Unit) {
    FilledTonalButton(onClick = onClick, modifier = Modifier.heightIn(min = Spacing.MinTarget)) {
        Icon(icon, contentDescription = null)
        Spacer(Modifier.width(Spacing.Small))
        Text(label)
    }
}

/** The canned replies of the stock call screen, plus one the user writes. */
@Composable
private fun QuickResponseDialog(onDismiss: () -> Unit, onSend: (String) -> Unit) {
    val replies = stringArrayResource(R.array.incall_quick_responses)
    var custom by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.incall_decline_with_message)) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                replies.forEach { reply ->
                    TextButton(onClick = { onSend(reply) }, modifier = Modifier.fillMaxWidth().heightIn(min = Spacing.RowHeight)) {
                        Text(reply, modifier = Modifier.fillMaxWidth(), style = MaterialTheme.typography.bodyLarge)
                    }
                }
                OutlinedTextField(
                    value = custom,
                    onValueChange = { custom = it },
                    label = { Text(stringResource(R.string.incall_custom_message)) },
                    modifier = Modifier.fillMaxWidth().padding(top = Spacing.Small)
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onSend(custom) }, enabled = custom.isNotBlank()) { Text(stringResource(R.string.incall_send_message)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.incall_message_cancel)) } }
    )
}
