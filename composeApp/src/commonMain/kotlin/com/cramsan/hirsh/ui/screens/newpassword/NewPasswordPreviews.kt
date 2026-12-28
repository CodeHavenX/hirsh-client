package com.cramsan.hirsh.ui.screens.newpassword

import androidx.compose.runtime.Composable
import com.cramsan.hirsh.ui.forms.FormErrors
import com.cramsan.hirsh.ui.preview.PreviewResponsive
import com.cramsan.hirsh.ui.screens.profile.PasswordField
import com.cramsan.hirsh.ui.screens.profile.PasswordFormState
import com.cramsan.hirsh.ui.screens.profile.SAME_PASSWORD_ERROR
import com.cramsan.hirsh.ui.screens.profile.WRONG_TEMPORARY_PASSWORD_ERROR
import com.cramsan.hirsh.ui.theme.HirshTheme

@PreviewResponsive
@Composable
private fun NewPasswordScreenPreview() {
    NewPasswordPreview(PasswordFormState())
}

@PreviewResponsive
@Composable
private fun NewPasswordScreenInvalidPreview() {
    NewPasswordPreview(
        PasswordFormState(
            currentPassword = "Temp0ral-2026",
            newPassword = "Temp0ral-2026",
            confirmPassword = "Temp0ral-2026",
            fieldErrors = FormErrors(
                mapOf(
                    PasswordField.CURRENT to WRONG_TEMPORARY_PASSWORD_ERROR,
                    PasswordField.NEW to SAME_PASSWORD_ERROR,
                ),
            ),
        ),
    )
}

@Composable
private fun NewPasswordPreview(uiState: PasswordFormState) {
    HirshTheme {
        NewPasswordScreenContent(
            uiState = uiState,
            onCurrentPasswordChange = {},
            onNewPasswordChange = {},
            onConfirmPasswordChange = {},
            onUpdatePassword = {},
            onSignOut = {},
        )
    }
}
