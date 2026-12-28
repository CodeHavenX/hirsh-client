package com.cramsan.hirsh.ui.screens.profile

import androidx.compose.runtime.Composable
import com.cramsan.hirsh.model.Session
import com.cramsan.hirsh.ui.forms.FormErrors
import com.cramsan.hirsh.ui.forms.REQUIRED_TEXT
import com.cramsan.hirsh.ui.preview.PreviewResponsive
import com.cramsan.hirsh.ui.theme.HirshTheme

@PreviewResponsive
@Composable
private fun ProfileScreenPreview() {
    HirshTheme {
        ProfileScreenContent(
            uiState = ProfileUiState(
                session = Session(username = "drpatel", displayName = "Dr. A. Patel", roles = listOf("PSYCHIATRIST")),
            ),
            onCurrentPasswordChange = {},
            onNewPasswordChange = {},
            onConfirmPasswordChange = {},
            onUpdatePassword = {},
            onSignOut = {},
        )
    }
}

/** A refused password change: each invalid field says how to fix it. */
@PreviewResponsive
@Composable
private fun ProfileScreenInvalidPreview() {
    HirshTheme {
        ProfileScreenContent(
            uiState = ProfileUiState(
                password = PasswordFormState(
                    newPassword = "corta",
                    confirmPassword = "otra",
                    fieldErrors = FormErrors(
                        mapOf(
                            PasswordField.CURRENT to REQUIRED_TEXT,
                            PasswordField.NEW to "La nueva contrasena debe tener al menos 8 caracteres",
                            PasswordField.CONFIRM to "Las contrasenas no coinciden",
                        ),
                    ),
                ),
                session = Session(username = "drpatel", displayName = "Dr. A. Patel", roles = listOf("PSYCHIATRIST")),
            ),
            onCurrentPasswordChange = {},
            onNewPasswordChange = {},
            onConfirmPasswordChange = {},
            onUpdatePassword = {},
            onSignOut = {},
        )
    }
}
