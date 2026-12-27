package com.cramsan.hirsh.ui.screens.serversetup

import androidx.compose.runtime.Composable
import com.cramsan.hirsh.ui.preview.PreviewResponsive
import com.cramsan.hirsh.ui.theme.HirshTheme

@Composable
private fun Content(uiState: ServerSetupUiState, onCancel: (() -> Unit)? = null) {
    HirshTheme {
        ServerSetupScreenContent(
            uiState = uiState,
            onAddressChange = {},
            onConnect = {},
            onAcceptUnencrypted = {},
            onCancel = onCancel,
        )
    }
}

/** First launch: nothing to go back to. */
@PreviewResponsive
@Composable
private fun ServerSetupFirstLaunchPreview() = Content(ServerSetupUiState())

@PreviewResponsive
@Composable
private fun ServerSetupUnreachablePreview() =
    Content(ServerSetupUiState(address = "hiss.hospital.lcoal", error = UNREACHABLE_ERROR), onCancel = {})

@PreviewResponsive
@Composable
private fun ServerSetupUnencryptedPreview() =
    Content(ServerSetupUiState(address = "10.0.0.5:8080", unencryptedOrigin = "http://10.0.0.5:8080"), onCancel = {})
