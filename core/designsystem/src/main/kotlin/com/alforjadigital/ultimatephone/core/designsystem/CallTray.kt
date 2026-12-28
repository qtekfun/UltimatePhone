package com.alforjadigital.ultimatephone.core.designsystem

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** The colour of the call tray and of the slider track at rest. */
@Composable
internal fun callTrayColor(): Color = if (isDarkSurface()) MaterialTheme.colorScheme.surfaceContainer else MaterialTheme.colorScheme.surfaceContainerHigh

/** The colour of what lies on the tray: the tiles that are off and the groove of the selector. */
@Composable
private fun onTrayColor(): Color = if (isDarkSurface()) MaterialTheme.colorScheme.surfaceContainerHighest else MaterialTheme.colorScheme.surface

/** The rounded panel at the bottom of an ongoing call that holds all its controls. */
@Composable
fun CallTray(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = modifier.fillMaxWidth().background(callTrayColor(), RoundedCornerShape(TrayCorner)).padding(TrayPadding),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(TrayGap),
        content = content
    )
}

/**
 * One control of the call tray, with the label inside. On, it is filled with the primary colour and its corners tighten, so the
 * state does not depend on colour alone.
 *
 * - [checked] null: a one-shot action (add call). [active] makes it look "on" without being an on/off control (record).
 * - [checked] true/false: an on/off control; [stateDescription] ("On"/"Off") is what TalkBack says.
 *
 * @param inline icon and label side by side, for the wide secondary actions; otherwise the label goes under the icon.
 */
@Composable
fun CallTile(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    checked: Boolean? = null,
    active: Boolean = checked == true,
    enabled: Boolean = true,
    stateDescription: String? = null,
    inline: Boolean = false,
    height: Dp = 80.dp
) {
    val scheme = MaterialTheme.colorScheme
    val container by animateColorAsState(if (active) scheme.primary else onTrayColor(), motionEffectsSpec(), label = "tileContainer")
    val content by animateColorAsState(if (active) scheme.onPrimary else scheme.onSurface, motionEffectsSpec(), label = "tileContent")
    val corner by animateDpAsState(if (active) TileCornerOn else height / 2, motionSpatialSpec(), label = "tileCorner")
    val interaction = remember { MutableInteractionSource() }
    val press = if (checked != null) {
        Modifier.toggleable(checked, interaction, ripple(), enabled, Role.Switch) { onClick() }
    } else {
        Modifier.clickable(interaction, ripple(), enabled, role = Role.Button, onClick = onClick)
    }
    val shape = RoundedCornerShape(corner.coerceAtLeast(0.dp))
    val body = modifier
        .heightIn(min = height)
        .pressScale(interaction)
        .alpha(if (enabled) 1f else DISABLED_ALPHA)
        .clip(shape)
        .background(container)
        .then(press)
        .semantics { if (stateDescription != null) this.stateDescription = stateDescription }
    CompositionLocalProvider(LocalContentColor provides content) {
        if (inline) {
            Row(
                modifier = body.padding(horizontal = Spacing.Medium, vertical = Spacing.Small),
                horizontalArrangement = Arrangement.spacedBy(Spacing.Small, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(icon, contentDescription = null, modifier = Modifier.size(InlineIcon))
                Text(label, style = MaterialTheme.typography.labelLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        } else {
            Column(
                modifier = body.padding(horizontal = Spacing.XSmall, vertical = Spacing.Small),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(Spacing.XSmall, Alignment.CenterVertically)
            ) {
                Icon(icon, contentDescription = null, modifier = Modifier.size(TileIcon))
                Text(
                    label,
                    style = MaterialTheme.typography.labelMedium,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/** One choice of a [CallSelector]. */
data class CallSelectorOption<T>(val value: T, val label: String, val icon: ImageVector)

/**
 * A groove with a pill that slides to the chosen option: where the sound of the call goes. One tap picks; TalkBack reads it as a
 * group of radio buttons called [title]. The label goes under the icon when there is little width or the text is large.
 */
@Composable
fun <T> CallSelector(title: String, options: List<CallSelectorOption<T>>, selected: T, onSelected: (T) -> Unit, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val index = options.indexOfFirst { it.value == selected }
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .background(onTrayColor(), CircleShape)
            .padding(SelectorInset)
            .selectableGroup()
            .semantics { contentDescription = title }
    ) {
        val fontScale = LocalDensity.current.fontScale
        val segment = maxWidth / options.size.coerceAtLeast(1)
        val stacked = segment < InlineSegment * fontScale
        val height = if (stacked) SelectorStackedHeight * fontScale.coerceAtLeast(1f) else SelectorHeight
        val x by animateDpAsState(segment * index.coerceAtLeast(0), motionSpatialSpec(), label = "selectorPill")
        if (index >= 0) Box(Modifier.offset(x = x).width(segment).height(height).background(scheme.primary, CircleShape))
        Row(modifier = Modifier.fillMaxWidth().height(height)) {
            options.forEachIndexed { i, option ->
                val color by animateColorAsState(if (i == index) scheme.onPrimary else scheme.onSurface, motionEffectsSpec(), label = "selectorText")
                val cell = Modifier.weight(1f).fillMaxHeight().clip(CircleShape)
                    .selectable(selected = i == index, role = Role.RadioButton, onClick = { onSelected(option.value) })
                CompositionLocalProvider(LocalContentColor provides color) {
                    if (stacked) {
                        Column(cell, Arrangement.Center, Alignment.CenterHorizontally) { SelectorContent(option, MaterialTheme.typography.labelSmall) }
                    } else {
                        Row(cell, Arrangement.spacedBy(SelectorGap, Alignment.CenterHorizontally), Alignment.CenterVertically) {
                            SelectorContent(option, MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SelectorContent(option: CallSelectorOption<*>, style: TextStyle) {
    Icon(option.icon, contentDescription = null, modifier = Modifier.size(SelectorIcon))
    Text(option.label, style = style, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

private val TrayCorner = 40.dp
private val TrayPadding = 16.dp
private val TrayGap = 12.dp
private val TileCornerOn = 24.dp
private val TileIcon = 26.dp
private val InlineIcon = 22.dp
private val SelectorInset = 4.dp
private val SelectorHeight = 48.dp
private val SelectorStackedHeight = 52.dp
private val SelectorIcon = 20.dp
private val SelectorGap = 6.dp
private val InlineSegment = 104.dp
private const val DISABLED_ALPHA = 0.38f
