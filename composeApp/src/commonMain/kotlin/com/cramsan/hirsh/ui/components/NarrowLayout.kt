package com.cramsan.hirsh.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.cramsan.hirsh.ui.theme.HissFaint

/**
 * Below this width, as on a phone, what sits side by side is stacked instead. Compare it with the
 * width a component really gets, not with the window's.
 */
val NARROW_LAYOUT_WIDTH = 600.dp

/** The two halves of a page: side by side, or [second] under [first] where the width is narrow. */
@Composable
fun TwoPanes(
    modifier: Modifier = Modifier,
    firstWeight: Float = 1f,
    gap: Dp = 28.dp,
    itemSpacing: Dp = 14.dp,
    divided: Boolean = false,
    first: @Composable ColumnScope.() -> Unit,
    second: @Composable ColumnScope.() -> Unit,
) {
    val items = Arrangement.spacedBy(itemSpacing)
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        if (maxWidth < NARROW_LAYOUT_WIDTH) {
            Column(verticalArrangement = Arrangement.spacedBy(gap)) {
                Column(verticalArrangement = items, content = first)
                Column(verticalArrangement = items, content = second)
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                Column(modifier = Modifier.weight(firstWeight), verticalArrangement = items, content = first)
                Column(
                    modifier = if (divided) Modifier.weight(1f).dashedStartBorder(HissFaint).padding(start = gap) else Modifier.weight(1f),
                    verticalArrangement = items,
                    content = second,
                )
            }
        }
    }
}

private fun Modifier.dashedStartBorder(color: Color): Modifier = drawBehind {
    drawLine(
        color = color,
        start = Offset(0f, 0f),
        end = Offset(0f, size.height),
        strokeWidth = 1.dp.toPx(),
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 3.dp.toPx())),
    )
}
