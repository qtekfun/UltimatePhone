package com.alforjadigital.ultimatephone.core.designsystem

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * What a call button does: [Answer] is green, [End] is red. They use the fixed call colours ([callColors]), which do not
 * follow the wallpaper: a call button must always read as green or red.
 */
enum class CallButtonKind { Answer, End }

/**
 * A wide pill button in the call colours that turns into a rounded square while pressed: "Call" under the keypad, "End call" on
 * the call screen.
 *
 * @param height minimum height; 64 to 80 dp is right for the main call action.
 */
@Composable
fun CallPillButton(kind: CallButtonKind, label: String, onClick: () -> Unit, modifier: Modifier = Modifier, height: Dp = 72.dp) {
    val colors = callColors()
    val answer = kind == CallButtonKind.Answer
    val interaction = remember { MutableInteractionSource() }
    Button(
        onClick = onClick,
        interactionSource = interaction,
        modifier = modifier.heightIn(min = height).pressScale(interaction),
        shape = pressedShape(interaction, resting = height / 2, pressed = PressedCallCorner),
        contentPadding = PaddingValues(horizontal = Spacing.Medium, vertical = Spacing.Small),
        colors = ButtonDefaults.buttonColors(
            containerColor = if (answer) colors.answer else colors.decline,
            contentColor = if (answer) colors.onAnswer else colors.onDecline
        )
    ) {
        Icon(if (answer) Icons.Filled.Call else Icons.Filled.CallEnd, contentDescription = null, modifier = Modifier.size(CallIcon))
        Text(label, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(start = Spacing.Small))
    }
}

/**
 * Decline and Answer as two joined buttons, for those who prefer a tap to [CallSlider]. Answer is larger and stronger, so the
 * two are told apart by size, colour, icon and word.
 */
@Composable
fun CallAnswerBar(declineLabel: String, answerLabel: String, onDecline: () -> Unit, onAnswer: () -> Unit, modifier: Modifier = Modifier, height: Dp = 92.dp) {
    val colors = callColors()
    Row(
        modifier = modifier.widthIn(max = BarMaxWidth).fillMaxWidth().height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(BarGap)
    ) {
        BarButton(
            icon = Icons.Filled.CallEnd,
            label = declineLabel,
            onClick = onDecline,
            colors = ButtonDefaults.buttonColors(containerColor = colors.declineSoft, contentColor = colors.onDeclineSoft),
            shape = RoundedCornerShape(topStart = height / 2, bottomStart = height / 2, topEnd = JoinedCorner, bottomEnd = JoinedCorner),
            modifier = Modifier.weight(2f).fillMaxHeight().heightIn(min = height)
        )
        BarButton(
            icon = Icons.Filled.Call,
            label = answerLabel,
            onClick = onAnswer,
            colors = ButtonDefaults.buttonColors(containerColor = colors.answer, contentColor = colors.onAnswer),
            shape = RoundedCornerShape(topStart = JoinedCorner, bottomStart = JoinedCorner, topEnd = height / 2, bottomEnd = height / 2),
            modifier = Modifier.weight(3f).fillMaxHeight().heightIn(min = height)
        )
    }
}

@Composable
private fun BarButton(icon: ImageVector, label: String, onClick: () -> Unit, colors: ButtonColors, shape: Shape, modifier: Modifier) {
    val interaction = remember { MutableInteractionSource() }
    Button(
        onClick = onClick,
        interactionSource = interaction,
        modifier = modifier.pressScale(interaction),
        shape = shape,
        contentPadding = PaddingValues(horizontal = Spacing.Small, vertical = Spacing.Small),
        colors = colors
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Spacing.XSmall)) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(BarIcon))
            Text(label, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
        }
    }
}

private val CallIcon = 32.dp
private val PressedCallCorner = 20.dp
private val BarMaxWidth = 400.dp
private val BarGap = 6.dp
private val JoinedCorner = 16.dp
private val BarIcon = 28.dp
