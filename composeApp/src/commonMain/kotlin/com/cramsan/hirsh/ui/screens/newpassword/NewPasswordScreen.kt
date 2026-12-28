package com.cramsan.hirsh.ui.screens.newpassword

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.cramsan.hirsh.ui.components.ScreenHeader
import com.cramsan.hirsh.ui.screens.profile.PasswordCard
import com.cramsan.hirsh.ui.screens.profile.PasswordFormState
import org.koin.compose.viewmodel.koinViewModel

/** All that whoever has a temporary password can open. Changing it or signing out makes the session leave this page. */
@Composable
fun NewPasswordScreen(viewModel: NewPasswordViewModel = koinViewModel()) {
    val uiState by viewModel.uiState.collectAsState()

    NewPasswordScreenContent(
        uiState = uiState,
        onCurrentPasswordChange = viewModel.passwordForm::onCurrentPasswordChange,
        onNewPasswordChange = viewModel.passwordForm::onNewPasswordChange,
        onConfirmPasswordChange = viewModel.passwordForm::onConfirmPasswordChange,
        onUpdatePassword = viewModel.passwordForm::submit,
        onSignOut = viewModel::signOut,
    )
}

/** All rendering lives here, taking [uiState] as plain data, so `*Previews.kt` never needs a real ViewModel. */
@Composable
internal fun NewPasswordScreenContent(
    uiState: PasswordFormState,
    onCurrentPasswordChange: (String) -> Unit,
    onNewPasswordChange: (String) -> Unit,
    onConfirmPasswordChange: (String) -> Unit,
    onUpdatePassword: () -> Unit,
    onSignOut: () -> Unit,
) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            modifier = Modifier.verticalScroll(rememberScrollState()).padding(24.dp).testTag("new_password_scroll_container"),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            ScreenHeader(breadcrumb = "CUENTA ›", title = "Elige una nueva contrasena")
            Text(
                "Un administrador te dio una contrasena temporal. Cambiala por una propia para usar HISS.",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.widthIn(max = 500.dp),
            )
            PasswordCard(
                uiState = uiState,
                onCurrentPasswordChange = onCurrentPasswordChange,
                onNewPasswordChange = onNewPasswordChange,
                onConfirmPasswordChange = onConfirmPasswordChange,
                onUpdatePassword = onUpdatePassword,
                tagPrefix = "new_password",
                caption = "Nueva contrasena",
                currentPasswordLabel = "Contrasena temporal",
            )
            TextButton(onClick = onSignOut, modifier = Modifier.testTag("new_password_sign_out_button")) {
                Text("Cerrar sesion")
            }
        }
    }
}
