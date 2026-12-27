package com.cramsan.hirsh.ui.screens.serversetup

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.cramsan.hirsh.ui.components.FieldFontSize
import com.cramsan.hirsh.ui.components.FormTextField
import com.cramsan.hirsh.ui.components.PrimaryButton
import com.cramsan.hirsh.ui.components.RequiredFieldLabel
import com.cramsan.hirsh.ui.components.SecondaryButton
import com.cramsan.hirsh.ui.components.fieldShape
import com.cramsan.hirsh.ui.theme.HissInk
import com.cramsan.hirsh.ui.theme.HissWarn
import com.cramsan.hirsh.ui.theme.HissWarnWash
import org.koin.compose.viewmodel.koinViewModel

/** [onCancel] is null on first launch, when there is no server to go back to. */
@Composable
fun ServerSetupScreen(
    onConnected: () -> Unit,
    onCancel: (() -> Unit)?,
    viewModel: ServerSetupViewModel = koinViewModel(),
) {
    val uiState by viewModel.uiState.collectAsState()

    // The view model outlives this screen: without resetting it on the way out, the last "connected"
    // would close the screen as soon as it was opened again.
    DisposableEffect(viewModel) {
        viewModel.open()
        onDispose { viewModel.open() }
    }
    LaunchedEffect(uiState.connected) {
        if (uiState.connected) onConnected()
    }

    ServerSetupScreenContent(
        uiState = uiState,
        onAddressChange = viewModel::onAddressChange,
        onConnect = viewModel::connect,
        onAcceptUnencrypted = viewModel::acceptUnencrypted,
        onCancel = onCancel,
    )
}

/** All rendering lives here, taking [uiState] as plain data, so `*Previews.kt` never needs a real ViewModel. */
@Composable
internal fun ServerSetupScreenContent(
    uiState: ServerSetupUiState,
    onAddressChange: (String) -> Unit,
    onConnect: () -> Unit,
    onAcceptUnencrypted: () -> Unit,
    onCancel: (() -> Unit)?,
) {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Column(modifier = Modifier.widthIn(max = 420.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text("Conectar con el servidor", style = MaterialTheme.typography.headlineSmall)
            Text(
                "Escribe la direccion del servidor HISS de tu hospital. Si no la conoces, pidela al area de sistemas.",
                style = MaterialTheme.typography.bodyMedium,
            )
            FormTextField(
                value = uiState.address,
                onValueChange = onAddressChange,
                label = { RequiredFieldLabel("Direccion del servidor") },
                placeholder = "Ej: hiss.hospital.local",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = { onConnect() }),
                error = uiState.error,
                modifier = Modifier.fillMaxWidth().testTag("server_address_field"),
            )
            if (uiState.unencryptedOrigin != null) {
                UnencryptedWarning(uiState.unencryptedOrigin)
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                if (onCancel != null) {
                    SecondaryButton(
                        text = "Cancelar",
                        onClick = onCancel,
                        enabled = !uiState.isChecking,
                        modifier = Modifier.padding(end = 10.dp).testTag("server_cancel_button"),
                    )
                }
                if (uiState.unencryptedOrigin != null) {
                    PrimaryButton(
                        text = "Conectar sin cifrado",
                        onClick = onAcceptUnencrypted,
                        enabled = !uiState.isChecking,
                        modifier = Modifier.testTag("server_accept_unencrypted_button"),
                    )
                } else {
                    PrimaryButton(
                        text = if (uiState.isChecking) "Conectando..." else "Conectar",
                        onClick = onConnect,
                        enabled = !uiState.isChecking,
                        modifier = Modifier.testTag("server_connect_button"),
                    )
                }
            }
        }
    }
}

@Composable
private fun UnencryptedWarning(origin: String) {
    Surface(
        shape = fieldShape,
        color = HissWarnWash,
        border = BorderStroke(1.dp, HissWarn),
        modifier = Modifier.fillMaxWidth().testTag("server_unencrypted_warning"),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("La conexion no esta cifrada", color = HissWarn, fontSize = FieldFontSize, fontWeight = FontWeight.SemiBold)
            Text(
                "Se encontro HISS en $origin, pero otros equipos de la red podrian leer las contrasenas y los datos de " +
                    "los pacientes. Continua solo si el area de sistemas lo confirma.",
                color = HissInk,
                fontSize = FieldFontSize,
            )
        }
    }
}
