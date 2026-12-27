package com.cramsan.hirsh.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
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
