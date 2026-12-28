package com.cramsan.hirsh.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.cramsan.hirsh.ui.theme.HissFaint
import com.cramsan.hirsh.ui.theme.HissInk2
import hirsh_client.composeapp.generated.resources.Res
import hirsh_client.composeapp.generated.resources.close
import org.jetbrains.compose.resources.painterResource

/**
 * Top bar used by the 3 focused, no-sidebar "encounter" routes HISS-106
 * will add (historia clinica, nueva evolucion, ver evolucion) -- mirrors
 * `renderEncounterBar` in prototype/shared/components.js.
 */
@Composable
fun EncounterTopBar(
    title: String,
    onClose: () -> Unit,
    meta: @Composable RowScope.() -> Unit = {},
    actions: @Composable RowScope.() -> Unit = {},
) {
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f))
            .heightIn(min = 72.dp)
            .padding(horizontal = 24.dp, vertical = 8.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        if (maxWidth < NARROW_LAYOUT_WIDTH) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                CloseAndTitle(onClose) { Text(title, style = MaterialTheme.typography.titleSmall) }
                BarRow(content = meta)
                BarRow(content = actions)
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                CloseAndTitle(onClose, modifier = Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleSmall)
                    BarRow(content = meta)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), content = actions)
            }
        }
    }
}

@Composable
private fun CloseAndTitle(onClose: () -> Unit, modifier: Modifier = Modifier, texts: @Composable ColumnScope.() -> Unit) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .border(1.5.dp, HissFaint, RoundedCornerShape(8.dp))
                .clickable(onClick = onClose)
                .testTag("encounter_close_button"),
            contentAlignment = Alignment.Center,
        ) {
            Icon(painterResource(Res.drawable.close), contentDescription = "Cerrar", tint = HissInk2, modifier = Modifier.size(16.dp))
        }
        Column(content = texts)
    }
}

/** Continues on another line whatever doesn't fit on the first. */
@Composable
private fun BarRow(content: @Composable RowScope.() -> Unit) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) { content() }
}
