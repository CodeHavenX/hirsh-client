package com.cramsan.hirsh.ui.screens.login

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledIconToggleButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import hirsh_client.composeapp.generated.resources.Res
import hirsh_client.composeapp.generated.resources.expand_more
import hirsh_client.composeapp.generated.resources.visibility
import hirsh_client.composeapp.generated.resources.visibility_off
import org.jetbrains.compose.resources.painterResource
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun LoginScreen(
    onLoggedIn: () -> Unit,
    server: String,
    onChangeServer: (() -> Unit)?,
    viewModel: LoginViewModel = koinViewModel(),
) {
    val uiState by viewModel.uiState.collectAsState()
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }

    LaunchedEffect(uiState.loggedIn) {
        if (uiState.loggedIn) onLoggedIn()
    }

    LoginScreenContent(
        uiState = uiState,
        username = username,
        onUsernameChange = { username = it },
        password = password,
        onPasswordChange = { password = it },
        onSubmit = { viewModel.login(username, password) },
        server = server,
        onChangeServer = onChangeServer,
    )
}

/** All rendering lives here, taking [uiState] as plain data, so `*Previews.kt` never needs a real ViewModel. */
@Composable
internal fun LoginScreenContent(
    uiState: LoginUiState,
    username: String,
    onUsernameChange: (String) -> Unit,
    password: String,
    onPasswordChange: (String) -> Unit,
    onSubmit: () -> Unit,
    server: String = "",
    onChangeServer: (() -> Unit)? = null,
    showAdvancedOptions: Boolean = false,
) {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text("HISS", style = MaterialTheme.typography.headlineMedium)
        Text("Hospital Information System", style = MaterialTheme.typography.bodyMedium)
        Column(modifier = Modifier.width(320.dp).padding(top = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedTextField(
                value = username,
                onValueChange = onUsernameChange,
                label = { Text("Usuario") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                modifier = Modifier.fillMaxWidth().testTag("login_username_field"),
            )

            var showPassword by remember { mutableStateOf(false) }

            OutlinedTextField(
                value = password,
                onValueChange = onPasswordChange,
                label = { Text("Contrasena") },
                singleLine = true,
                trailingIcon = {
                    IconToggleButton(
                        checked = showPassword,
                        onCheckedChange = { showPassword = it },
                        modifier = Modifier.testTag("login_show_password_button"),
                    ) {
                        Icon(
                            painter = painterResource(
                                if (showPassword) Res.drawable.visibility_off else Res.drawable.visibility
                            ),
                            contentDescription = if (showPassword) "Ocultar contrasena" else "Mostrar contrasena",
                        )
                    }
                },
                visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Go),
                // Same guard as the button: Enter mustn't start a second sign-in.
                keyboardActions = KeyboardActions(onGo = { if (!uiState.isLoading) onSubmit() }),
                modifier = Modifier.fillMaxWidth().testTag("login_password_field"),
            )
            if (uiState.error != null) {
                Text(uiState.error.orEmpty(), color = MaterialTheme.colorScheme.error)
            }
            Button(
                onClick = onSubmit,
                enabled = !uiState.isLoading,
                modifier = Modifier.fillMaxWidth().testTag("login_submit_button"),
            ) {
                Text("Iniciar sesion")
            }
            // Only where the user can change it: elsewhere the address is an administrator's concern.
            if (onChangeServer != null) {
                AdvancedOptions(server, onChangeServer, enabled = !uiState.isLoading, initiallyExpanded = showAdvancedOptions)
            }
        }
    }
}

/** Rarely needed once the app is set up, so it stays folded away under the form. */
@Composable
private fun AdvancedOptions(server: String, onChangeServer: () -> Unit, enabled: Boolean, initiallyExpanded: Boolean) {
    var expanded by remember { mutableStateOf(initiallyExpanded) }

    Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        TextButton(
            onClick = { expanded = !expanded },
            colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onSurfaceVariant),
            modifier = Modifier.testTag("login_advanced_options_button"),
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
                    modifier = Modifier.testTag("login_change_server_button"),
                ) {
                    Text("Cambiar servidor")
                }
            }
        }
    }
}
