package com.cramsan.hirsh.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cramsan.hirsh.ui.theme.HissAccentWash
import com.cramsan.hirsh.ui.theme.HissFaint
import com.cramsan.hirsh.ui.theme.HissInk
import com.cramsan.hirsh.ui.theme.HissInk2
import com.cramsan.hirsh.ui.theme.HissRadiusDefault

/**
 * One column of a [DataTable] -- mirrors an entry in the `columns` array
 * passed to `renderDataTable` in prototype/shared/components.js. `content`
 * is a Composable slot (not a string renderer) so callers can embed other
 * components -- e.g. a [StatusBadge] cell -- directly.
 */
data class DataTableColumn<T>(
    val label: String,
    val weight: Float = 1f,
    val content: @Composable (T) -> Unit,
)

/**
 * Column-driven row list -- mirrors `renderDataTable` in
 * prototype/shared/components.js. Renders the header and all rows in a
 * plain [Column]; callers that need virtualization/scrolling wrap it in
 * their own scrollable container. [rowAlpha] covers dimmed/disabled rows
 * (e.g. `.tr-off`'s `opacity:.5` for an inactive account) without callers
 * having to reach into each cell individually. Where the width is narrow there are no columns: each
 * row lists its cells under one another, every one beside its label.
 */
@Composable
fun <T> DataTable(
    columns: List<DataTableColumn<T>>,
    rows: List<T>,
    onRowClick: ((T) -> Unit)? = null,
    isHighlighted: (T) -> Boolean = { false },
    rowAlpha: (T) -> Float = { 1f },
    rowTestTag: (T) -> String? = { null },
) {
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val narrow = maxWidth < NARROW_LAYOUT_WIDTH
        // Without columns there is nothing left to head, so an empty table would be an empty box.
        if (narrow && rows.isEmpty()) return@BoxWithConstraints
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, HissFaint, RoundedCornerShape(HissRadiusDefault)),
        ) {
            if (!narrow) ColumnLabels(columns)
            rows.forEachIndexed { index, row ->
                var rowModifier = Modifier
                    .fillMaxWidth()
                    .alpha(rowAlpha(row))
                    .background(if (isHighlighted(row)) HissAccentWash else MaterialTheme.colorScheme.surface)
                if (onRowClick != null) {
                    rowModifier = rowModifier.clickable { onRowClick(row) }
                }
                rowTestTag(row)?.let { tag -> rowModifier = rowModifier.testTag(tag) }
                rowModifier = rowModifier.padding(vertical = 12.dp, horizontal = 12.dp)
                // The highlight wash is light in both themes, so its text stays ink.
                val rowInk = if (isHighlighted(row)) HissInk else MaterialTheme.colorScheme.onSurface
                CompositionLocalProvider(LocalContentColor provides rowInk) {
                    if (narrow) StackedCells(columns, row, rowModifier) else CellsInColumns(columns, row, rowModifier)
                }
                if (index != rows.lastIndex) {
                    HorizontalDivider(color = HissFaint)
                }
            }
        }
    }
}

@Composable
private fun <T> ColumnLabels(columns: List<DataTableColumn<T>>) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f))
            .padding(vertical = 10.dp, horizontal = 12.dp),
    ) {
        columns.forEach { column -> ColumnLabel(column.label, Modifier.weight(column.weight)) }
    }
}

@Composable
private fun ColumnLabel(label: String, modifier: Modifier) {
    Text(text = label, fontFamily = FontFamily.Monospace, fontSize = 10.sp, color = HissInk2, modifier = modifier)
}

@Composable
private fun <T> CellsInColumns(columns: List<DataTableColumn<T>>, row: T, modifier: Modifier) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        columns.forEach { column ->
            Box(modifier = Modifier.weight(column.weight)) {
                column.content(row)
            }
        }
    }
}

/** A column without a label only decorates the end of a row, so it is left out. */
@Composable
private fun <T> StackedCells(columns: List<DataTableColumn<T>>, row: T, modifier: Modifier) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        columns.filter { it.label.isNotEmpty() }.forEach { column ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                ColumnLabel(column.label, Modifier.weight(1f).padding(end = 8.dp))
                Box(modifier = Modifier.weight(2f)) { column.content(row) }
            }
        }
    }
}
