package com.cramsan.hirsh.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.cramsan.hirsh.ui.theme.HissFaint
import com.cramsan.hirsh.ui.theme.HissRadiusDefault

/** Bordered surface that groups related content; clickable when [onClick] is given. Padding is the caller's. */
@Composable
fun HissCard(
    modifier: Modifier = Modifier,
    border: BorderStroke = BorderStroke(1.dp, HissFaint),
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val shape = RoundedCornerShape(HissRadiusDefault)
    val color = MaterialTheme.colorScheme.surface
    if (onClick != null) {
        Surface(onClick = onClick, shape = shape, color = color, border = border, modifier = modifier, content = content)
    } else {
        Surface(shape = shape, color = color, border = border, modifier = modifier, content = content)
    }
}
