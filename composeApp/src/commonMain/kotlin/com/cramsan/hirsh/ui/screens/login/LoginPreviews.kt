package com.cramsan.hirsh.ui.screens.login

import androidx.compose.runtime.Composable
import com.cramsan.hirsh.ui.preview.PreviewResponsive
import com.cramsan.hirsh.ui.theme.HirshTheme

@PreviewResponsive
@Composable
private fun LoginScreenPreview() {
    HirshTheme {
        LoginScreenContent(
            uiState = LoginUiState(),
            username = "",
            onUsernameChange = {},
            password = "",
            onPasswordChange = {},
            onSubmit = {},
        )
    }
}

/** Where the user chose the server, it's shown and can be changed. */
@PreviewResponsive
@Composable
private fun LoginScreenWithServerPreview() {
    HirshTheme {
        LoginScreenContent(
            uiState = LoginUiState(),
            username = "",
            onUsernameChange = {},
            password = "",
            onPasswordChange = {},
            onSubmit = {},
            server = "https://hiss.hospital.local",
            onChangeServer = {},
        )
    }
}
