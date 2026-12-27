package com.cramsan.hirsh.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cramsan.hirsh.ui.theme.HissAccent
import com.cramsan.hirsh.ui.theme.HissAccentWash
import com.cramsan.hirsh.ui.theme.HissInk

/** Explains, under a field, why it has nothing to choose from. The link is for whoever can fix that. */
@Composable
fun FieldNotice(text: String, testTag: String, linkText: String? = null, onLinkClick: (() -> Unit)? = null) {
    Surface(shape = fieldShape, color = HissAccentWash, modifier = Modifier.fillMaxWidth().testTag(testTag)) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            // The wash is light in both themes, so its text stays ink.
            Text(text, fontSize = 12.sp, color = HissInk)
            if (linkText != null && onLinkClick != null) {
                Text(
                    linkText,
                    fontSize = 12.sp,
                    color = HissAccent,
                    textDecoration = TextDecoration.Underline,
                    modifier = Modifier.clickable(onClick = onLinkClick).testTag("${testTag}_link"),
                )
            }
        }
    }
}
