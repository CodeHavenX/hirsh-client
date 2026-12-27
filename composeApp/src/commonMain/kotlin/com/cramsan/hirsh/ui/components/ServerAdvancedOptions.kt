package com.cramsan.hirsh.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import hirsh_client.composeapp.generated.resources.Res
import hirsh_client.composeapp.generated.resources.expand_more
import org.jetbrains.compose.resources.painterResource

/** Changing the server is rarely needed once the app is set up, so it stays folded away. [tagPrefix] tells screens apart. */
@Composable
fun ServerAdvancedOptions(
    server: String,
    onChangeServer: () -> Unit,
    tagPrefix: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    initiallyExpanded: Boolean = false,
) {
    var expanded by remember { mutableStateOf(initiallyExpanded) }

    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        TextButton(
            onClick = { expanded = !expanded },
            colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onSurfaceVariant),
            modifier = Modifier.testTag("${tagPrefix}_advanced_options_button"),
        ) {
            Text("Opciones avanzadas", style = MaterialTheme.typography.bodySmall)
            Icon(
                painter = painterResource(Res.drawable.expand_more),
                contentDescription = null,
                modifier = Modifier.size(18.dp).rotate(if (expanded) 180f else 0f),
            )
        }
        AnimatedVisibility(visible = expanded) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Servidor: $server", style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
                TextButton(
                    onClick = onChangeServer,
                    enabled = enabled,
                    modifier = Modifier.testTag("${tagPrefix}_change_server_button"),
                ) {
                    Text("Cambiar servidor")
                }
            }
        }
    }
}
