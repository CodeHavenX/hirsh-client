package com.cramsan.hirsh.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.cramsan.hirsh.ui.theme.HissFaint
import com.cramsan.hirsh.ui.theme.HissInk2

/** [EmptyBox] for a list the user is expected to fill: says why it matters and offers the first step. */
@Composable
fun EmptyListPrompt(title: String, text: String, actionText: String, onAction: () -> Unit, testTag: String) {
    Surface(
        shape = fieldShape,
        color = Color.Transparent,
        border = BorderStroke(1.dp, HissFaint),
        modifier = Modifier.fillMaxWidth().testTag(testTag),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 36.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(title, fontSize = FieldFontSize, fontWeight = FontWeight.SemiBold)
            Text(text, style = MaterialTheme.typography.bodySmall, color = HissInk2, textAlign = TextAlign.Center)
            PrimaryButton(
                text = actionText,
                onClick = onAction,
                modifier = Modifier.padding(top = 10.dp).testTag("${testTag}_button"),
            )
        }
    }
}
