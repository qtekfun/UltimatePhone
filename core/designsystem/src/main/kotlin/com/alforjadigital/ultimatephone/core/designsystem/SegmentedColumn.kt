package com.alforjadigital.ultimatephone.core.designsystem

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.ParentDataModifier
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp

private object Segment : ParentDataModifier {
    override fun Density.modifyParentData(parentData: Any?): Any = Segment
}

/** Marks a row that is a card of its own inside a [SettingsGroup]; it does nothing anywhere else. */
internal fun Modifier.segment(): Modifier = this then Segment

/** Whether a gap goes above each child: around every row, and never between two loose pieces such as a text and its button. */
internal fun gapsAbove(isRow: List<Boolean>): List<Boolean> = isRow.mapIndexed { index, row -> index > 0 && (row || isRow[index - 1]) }

private val SegmentGap = 2.dp
private val SegmentCorner = 5.dp

/**
 * A column drawn as one rounded group: each row stands on a card of its own, separated from the next one by a small gap, and
 * whatever is not a row (a text, a field, a button) shares a card with its neighbours. Children without height leave no trace.
 */
@Composable
internal fun SegmentedColumn(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val color = MaterialTheme.colorScheme.surfaceContainer
    val cards = remember { mutableStateOf(emptyList<IntRange>()) }
    Layout(
        content = content,
        modifier = modifier.fillMaxWidth().clip(MaterialTheme.shapes.large).drawBehind {
            cards.value.forEach { card ->
                drawRoundRect(
                    color,
                    topLeft = Offset(0f, card.first.toFloat()),
                    size = Size(size.width, (card.last - card.first).toFloat()),
                    cornerRadius = CornerRadius(SegmentCorner.toPx())
                )
            }
        }
    ) { measurables, constraints ->
        val placeables = measurables.map { it to it.measure(constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity)) }.filter { it.second.height > 0 }
        val gaps = gapsAbove(placeables.map { it.first.parentData == Segment })
        val tops = IntArray(placeables.size)
        val found = mutableListOf<IntRange>()
        var y = 0
        var start = 0
        placeables.forEachIndexed { index, (_, placeable) ->
            if (gaps[index]) {
                found += start..y
                y += SegmentGap.roundToPx()
                start = y
            }
            tops[index] = y
            y += placeable.height
        }
        if (placeables.isNotEmpty()) found += start..y
        cards.value = found
        layout(constraints.maxWidth, y) { placeables.forEachIndexed { index, (_, placeable) -> placeable.placeRelative(0, tops[index]) } }
    }
}
