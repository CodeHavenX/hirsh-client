package com.cramsan.hirsh.ui.components

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cramsan.hirsh.ui.theme.HissAccent
import com.cramsan.hirsh.ui.theme.HissRadiusTag

/** Line under the title of a screen only administrators can open. */
@Composable
fun AdminOnlyNote(modifier: Modifier = Modifier) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier,
    ) {
        Text(
            "ADMIN",
            fontFamily = FontFamily.Monospace,
            fontSize = 8.sp,
            letterSpacing = 0.48.sp,
            color = HissAccent,
            modifier = Modifier
                .border(1.dp, HissAccent, RoundedCornerShape(HissRadiusTag))
                .padding(horizontal = 5.dp, vertical = 1.dp),
        )
        Text(
            "Visible solo para administradores",
            fontFamily = FontFamily.Monospace,
            fontSize = 10.sp,
            color = HissAccent,
        )
    }
}
