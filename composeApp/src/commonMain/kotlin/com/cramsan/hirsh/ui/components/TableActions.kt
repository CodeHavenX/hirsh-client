package com.cramsan.hirsh.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextDecoration
import com.cramsan.hirsh.ui.theme.HissAccent

/** A link in a table's actions column; [color] tints a destructive one. */
data class TableAction(
    val text: String,
    val testTag: String,
    val color: Color = HissAccent,
    val onClick: () -> Unit,
)

/** The links of one row of a [DataTable], wrapping when the column is too narrow for them. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TableActions(actions: List<TableAction>) {
    FlowRow {
        actions.forEachIndexed { index, action ->
            if (index > 0) Text(" · ", fontSize = FieldFontSize, color = MaterialTheme.colorScheme.onSurface)
            Text(
                action.text,
                fontSize = FieldFontSize,
                color = action.color,
                textDecoration = TextDecoration.Underline,
                modifier = Modifier.clickable(onClick = action.onClick).testTag(action.testTag),
            )
        }
    }
}
