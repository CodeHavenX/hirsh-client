package com.cramsan.hirsh.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cramsan.hirsh.ui.theme.HissInk2

/** A screen's title. [singleLine] cuts a long one off with an ellipsis instead of wrapping it. */
@Composable
fun ScreenTitle(text: String, modifier: Modifier = Modifier, singleLine: Boolean = false) {
    Text(
        text,
        style = MaterialTheme.typography.headlineSmall.copy(fontSize = 20.sp, fontWeight = FontWeight.Bold),
        maxLines = if (singleLine) 1 else Int.MAX_VALUE,
        overflow = if (singleLine) TextOverflow.Ellipsis else TextOverflow.Clip,
        modifier = modifier,
    )
}

/** [ScreenTitle] under the path that leads to it, e.g. "PACIENTES ›". */
@Composable
fun ScreenHeader(breadcrumb: String, title: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        Text(breadcrumb, fontFamily = FontFamily.Monospace, fontSize = 10.sp, color = HissInk2)
        ScreenTitle(title)
    }
}

/**
 * The top of a page: its title, under a [breadcrumb] if it has one, and beside it the page's
 * [actions]. Where the width is narrow these go below, on as many lines as they need. [singleLine]
 * cuts a long title off, but only where the actions share its line.
 */
@Composable
fun PageHeader(
    title: String,
    modifier: Modifier = Modifier,
    breadcrumb: String? = null,
    singleLine: Boolean = false,
    actionGap: Dp = 8.dp,
    actions: @Composable () -> Unit,
) {
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        if (maxWidth < NARROW_LAYOUT_WIDTH) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                HeaderTitle(title, breadcrumb, singleLine = false)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) { actions() }
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(actionGap)) {
                HeaderTitle(title, breadcrumb, singleLine, modifier = Modifier.weight(1f))
                actions()
            }
        }
    }
}

@Composable
private fun HeaderTitle(title: String, breadcrumb: String?, singleLine: Boolean, modifier: Modifier = Modifier) {
    if (breadcrumb == null) {
        ScreenTitle(title, modifier = modifier, singleLine = singleLine)
    } else {
        ScreenHeader(breadcrumb = breadcrumb, title = title, modifier = modifier)
    }
}
