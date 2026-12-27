package com.cramsan.hirsh.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

private val ButtonPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)

/** Filled button for a screen's main action (save, register, sign). */
@Composable
fun PrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = fieldShape,
        contentPadding = ButtonPadding,
        modifier = modifier,
    ) {
        Text(text, fontSize = FieldFontSize, fontWeight = FontWeight.Medium)
    }
}

/** Outlined companion to [PrimaryButton]; [color] tints border and text, e.g. for a destructive action. */
@Composable
fun SecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    color: Color = MaterialTheme.colorScheme.onSurface,
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        shape = fieldShape,
        border = BorderStroke(1.5.dp, color),
        contentPadding = ButtonPadding,
        modifier = modifier,
    ) {
        Text(text, fontSize = FieldFontSize, fontWeight = FontWeight.Medium, color = color)
    }
}
