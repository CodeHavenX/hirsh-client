package com.cramsan.hirsh.ui.screens.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cramsan.hirsh.ui.components.BadgeTone
import com.cramsan.hirsh.ui.components.FieldFontSize
import com.cramsan.hirsh.ui.components.FormSectionCaption
import com.cramsan.hirsh.ui.components.FormTextField
import com.cramsan.hirsh.ui.components.HissCard
import com.cramsan.hirsh.ui.components.InitialsAvatar
import com.cramsan.hirsh.ui.components.KeyValueRow
import com.cramsan.hirsh.ui.components.PrimaryButton
import com.cramsan.hirsh.ui.components.RequiredFieldLabel
import com.cramsan.hirsh.ui.components.ScreenHeader
import com.cramsan.hirsh.ui.components.StatusBadge
import com.cramsan.hirsh.ui.forms.FormErrorSummary
import com.cramsan.hirsh.ui.forms.revealWhenInvalid
import com.cramsan.hirsh.ui.theme.HissInk2
import com.cramsan.hirsh.ui.theme.HissRadiusDefault
import com.cramsan.hirsh.ui.theme.HissSuccess
import org.koin.compose.viewmodel.koinViewModel

private val fieldShape = RoundedCornerShape(HissRadiusDefault)

@Composable
fun ProfileScreen(
    onSignedOut: () -> Unit,
    viewModel: ProfileViewModel = koinViewModel(),
) {
    val uiState by viewModel.uiState.collectAsState()

    ProfileScreenContent(
        uiState = uiState,
        onCurrentPasswordChange = viewModel::onCurrentPasswordChange,
        onNewPasswordChange = viewModel::onNewPasswordChange,
        onConfirmPasswordChange = viewModel::onConfirmPasswordChange,
        onUpdatePassword = viewModel::updatePassword,
        onSignOut = {
            viewModel.signOut()
            onSignedOut()
        },
    )
}

/** All rendering lives here, taking [uiState] as plain data, so `*Previews.kt` never needs a real ViewModel. */
@Composable
internal fun ProfileScreenContent(
    uiState: ProfileUiState,
    onCurrentPasswordChange: (String) -> Unit,
    onNewPasswordChange: (String) -> Unit,
    onConfirmPasswordChange: (String) -> Unit,
    onUpdatePassword: () -> Unit,
    onSignOut: () -> Unit,
) {
    val session = uiState.session

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp).testTag("profile_scroll_container"),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        ScreenHeader(breadcrumb = "CUENTA ›", title = "Mi perfil")

        if (session != null) {
            AccountCard(displayName = session.displayName, username = session.username, role = session.roles.joinToString(", "))
        }

        PasswordCard(
            uiState = uiState,
            onCurrentPasswordChange = onCurrentPasswordChange,
            onNewPasswordChange = onNewPasswordChange,
            onConfirmPasswordChange = onConfirmPasswordChange,
            onUpdatePassword = onUpdatePassword,
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = onSignOut, modifier = Modifier.testTag("profile_sign_out_button")) {
                Text("Cerrar sesion")
            }
        }
    }
}

@Composable
private fun AccountCard(displayName: String, username: String, role: String) {
    HissCard(modifier = Modifier.width(500.dp)) {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                InitialsAvatar(displayName)
                Column(modifier = Modifier.padding(start = 12.dp).weight(1f)) {
                    Text(displayName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Text(username, fontFamily = FontFamily.Monospace, fontSize = 11.sp, color = HissInk2)
                }
                StatusBadge(text = role, tone = BadgeTone.Neutral)
            }
            KeyValueRow("Nombre completo", displayName)
            KeyValueRow("Usuario") {
                Text(username, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.labelMedium)
            }
            KeyValueRow("Rol", role)
            Text(
                "Nombre, usuario y rol son gestionados por un administrador",
                fontSize = 11.sp,
                color = HissInk2,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}

@Composable
private fun PasswordCard(
    uiState: ProfileUiState,
    onCurrentPasswordChange: (String) -> Unit,
    onNewPasswordChange: (String) -> Unit,
    onConfirmPasswordChange: (String) -> Unit,
    onUpdatePassword: () -> Unit,
) {
    HissCard(modifier = Modifier.width(500.dp)) {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            FormSectionCaption("Cambiar contrasena")
            FormTextField(
                value = uiState.currentPassword,
                onValueChange = onCurrentPasswordChange,
                label = { RequiredFieldLabel("Contrasena actual") },
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Next),
                error = uiState.fieldErrors[PasswordField.CURRENT],
                modifier = Modifier.fillMaxWidth().revealWhenInvalid(uiState.fieldErrors, PasswordField.CURRENT)
                    .testTag("profile_current_password_field"),
            )
            FormTextField(
                value = uiState.newPassword,
                onValueChange = onNewPasswordChange,
                label = { RequiredFieldLabel("Nueva contrasena") },
                placeholder = "minimo 8 caracteres",
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Next),
                error = uiState.fieldErrors[PasswordField.NEW],
                modifier = Modifier.fillMaxWidth().revealWhenInvalid(uiState.fieldErrors, PasswordField.NEW)
                    .testTag("profile_new_password_field"),
            )
            FormTextField(
                value = uiState.confirmPassword,
                onValueChange = onConfirmPasswordChange,
                label = { RequiredFieldLabel("Confirmar nueva contrasena") },
                placeholder = "repetir nueva contrasena",
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { onUpdatePassword() }),
                error = uiState.fieldErrors[PasswordField.CONFIRM],
                modifier = Modifier.fillMaxWidth().revealWhenInvalid(uiState.fieldErrors, PasswordField.CONFIRM)
                    .testTag("profile_confirm_password_field"),
            )
            FormErrorSummary(uiState.fieldErrors, uiState.error)
            if (uiState.updated) {
                Text("Contrasena actualizada.", color = HissSuccess, fontSize = FieldFontSize)
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                PrimaryButton(
                    text = "Actualizar contrasena",
                    onClick = onUpdatePassword,
                    enabled = !uiState.isSaving,
                    modifier = Modifier.testTag("profile_update_password_button"),
                )
            }
        }
    }
}
