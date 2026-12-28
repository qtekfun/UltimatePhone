package com.alforjadigital.ultimatephone.core.designsystem

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonColors
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.ToggleButtonShapes
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/**
 * A filter button in the app's style: a rounded square that becomes a filled pill, with a check mark, when it is selected, so
 * the selection is never shown by colour alone. Use it for filters that change what a list shows ("Missed", a SIM, a group);
 * for a state label that cannot be clicked use [StatusChip].
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ChoiceChip(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    ToggleButton(
        checked = selected,
        onCheckedChange = { onClick() },
        modifier = modifier.heightIn(min = Spacing.MinTarget),
        shapes = choiceShapes(),
        colors = choiceColors()
    ) {
        AnimatedVisibility(visible = selected) {
            Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.padding(end = Spacing.Small).size(CheckSize))
        }
        Text(label, style = MaterialTheme.typography.labelLarge, maxLines = 1)
    }
}

private val CheckSize = 18.dp

/** Rounded square, tighter while pressed, a pill when chosen. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun choiceShapes(): ToggleButtonShapes =
    ToggleButtonShapes(shape = MaterialTheme.shapes.small, pressedShape = MaterialTheme.shapes.extraSmall, checkedShape = CircleShape)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun choiceColors(): ToggleButtonColors = ToggleButtonDefaults.colors(
    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
    checkedContainerColor = MaterialTheme.colorScheme.primary,
    checkedContentColor = MaterialTheme.colorScheme.onPrimary
)
