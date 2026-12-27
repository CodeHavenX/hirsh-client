package com.cramsan.hirsh.ui.screens.accesshistory

import androidx.compose.runtime.Composable
import com.cramsan.hirsh.model.AccessAction
import com.cramsan.hirsh.model.AccessLogEntry
import com.cramsan.hirsh.ui.components.LoadError
import com.cramsan.hirsh.ui.preview.PreviewResponsive
import com.cramsan.hirsh.ui.theme.HirshTheme

private const val PHYSICIAN = "3f2504e0-4f89-41d3-9a0c-0305e82c3301"
private const val NURSE = "9b1deb4d-3b7d-4bad-9bdd-2b0d7b3dcb6d"
private const val PATIENT = "07c98942-3654-4034-b960-f3265814e214"

private val previewEntries = listOf(
    AccessLogEntry("e1", PHYSICIAN, AccessAction.RECORD_READ, "24 Sep 2026 · 11:05", "10.20.30.41", patientId = PATIENT),
    AccessLogEntry("e2", PHYSICIAN, AccessAction.PATIENT_MODIFIED, "24 Sep 2026 · 11:02", "10.20.30.41", patientId = PATIENT),
    AccessLogEntry("e3", NURSE, AccessAction.RECORD_READ, "23 Sep 2026 · 18:40", "10.20.30.57", patientId = "1e0697d0-f3e4-4755-85ad-d888d2b15f9d"),
    AccessLogEntry("e4", NURSE, AccessAction.LOGIN, "23 Sep 2026 · 18:39", "10.20.30.57"),
)

@PreviewResponsive
@Composable
private fun AccessHistoryScreenPreview() {
    HirshTheme {
        AccessHistoryScreenContent(
            uiState = AccessHistoryUiState(isLoading = false, entries = previewEntries, totalEntries = 132),
            onRetry = {},
        )
    }
}

@PreviewResponsive
@Composable
private fun AccessHistoryScreenEmptyPreview() {
    HirshTheme {
        AccessHistoryScreenContent(uiState = AccessHistoryUiState(isLoading = false), onRetry = {})
    }
}

@PreviewResponsive
@Composable
private fun AccessHistoryScreenLoadErrorPreview() {
    HirshTheme {
        AccessHistoryScreenContent(
            uiState = AccessHistoryUiState(isLoading = false, loadError = LoadError.UNREACHABLE),
            onRetry = {},
        )
    }
}
