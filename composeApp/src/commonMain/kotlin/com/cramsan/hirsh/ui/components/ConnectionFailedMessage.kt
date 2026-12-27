package com.cramsan.hirsh.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp

/** Shown when the app starts but its server doesn't answer. [onChangeServer] is null when the address is fixed. */
@Composable
fun ConnectionFailedMessage(server: String, onRetry: () -> Unit, onChangeServer: (() -> Unit)?, modifier: Modifier = Modifier) {
    Column(modifier = modifier.testTag("connection_failed"), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("No se pudo conectar con el servidor", style = MaterialTheme.typography.titleMedium)
        Text(
            "$server no responde. Revisa que este equipo este conectado a la red del hospital.",
            style = MaterialTheme.typography.bodyMedium,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PrimaryButton(text = "Reintentar", onClick = onRetry, modifier = Modifier.testTag("connection_retry_button"))
            if (onChangeServer != null) {
                SecondaryButton(
                    text = "Cambiar servidor",
                    onClick = onChangeServer,
                    modifier = Modifier.testTag("connection_change_server_button"),
                )
            }
        }
    }
}
