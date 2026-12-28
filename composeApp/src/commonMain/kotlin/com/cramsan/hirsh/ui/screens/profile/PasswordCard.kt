package com.cramsan.hirsh.ui.screens.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.cramsan.hirsh.ui.components.FieldFontSize
import com.cramsan.hirsh.ui.components.FormSectionCaption
import com.cramsan.hirsh.ui.components.FormTextField
import com.cramsan.hirsh.ui.components.HissCard
import com.cramsan.hirsh.ui.components.PrimaryButton
import com.cramsan.hirsh.ui.components.RequiredFieldLabel
import com.cramsan.hirsh.ui.forms.FormErrorSummary
import com.cramsan.hirsh.ui.forms.revealWhenInvalid
import com.cramsan.hirsh.ui.theme.HissSuccess

/** The fields of a [PasswordForm]. [tagPrefix] starts their test tags. */
@Composable
internal fun PasswordCard(
    uiState: PasswordFormState,
    onCurrentPasswordChange: (String) -> Unit,
    onNewPasswordChange: (String) -> Unit,
    onConfirmPasswordChange: (String) -> Unit,
    onUpdatePassword: () -> Unit,
    tagPrefix: String,
    caption: String = "Cambiar contrasena",
    currentPasswordLabel: String = "Contrasena actual",
) {
    HissCard(modifier = Modifier.width(500.dp)) {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            FormSectionCaption(caption)
            FormTextField(
                value = uiState.currentPassword,
                onValueChange = onCurrentPasswordChange,
                label = { RequiredFieldLabel(currentPasswordLabel) },
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Next),
                error = uiState.fieldErrors[PasswordField.CURRENT],
                modifier = Modifier.fillMaxWidth().revealWhenInvalid(uiState.fieldErrors, PasswordField.CURRENT)
                    .testTag("${tagPrefix}_current_password_field"),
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
                    .testTag("${tagPrefix}_new_password_field"),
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
                    .testTag("${tagPrefix}_confirm_password_field"),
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
                    modifier = Modifier.testTag("${tagPrefix}_update_password_button"),
                )
            }
        }
    }
}
