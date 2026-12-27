package com.cramsan.hirsh.ui.screens.accesshistory

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.cramsan.hirsh.ui.components.AccessLogTable
import com.cramsan.hirsh.ui.components.LoadErrorMessage
import com.cramsan.hirsh.ui.components.ScreenMessage
import com.cramsan.hirsh.ui.components.ScreenTitle
import com.cramsan.hirsh.ui.theme.HissInk2
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun AccessHistoryScreen(viewModel: AccessHistoryViewModel = koinViewModel()) {
    val uiState by viewModel.uiState.collectAsState()

    AccessHistoryScreenContent(uiState = uiState, onRetry = viewModel::retry)
}

/** All rendering lives here, taking [uiState] as plain data, so `*Previews.kt` never needs a real ViewModel. */
@Composable
internal fun AccessHistoryScreenContent(uiState: AccessHistoryUiState, onRetry: () -> Unit) {
    Column(modifier = Modifier.fillMaxSize().padding(24.dp)) {
        ScreenTitle("Registro de accesos", modifier = Modifier.testTag("access_history_title"))
        Column(
            modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(top = 16.dp).testTag("screen_scroll_container"),
        ) {
            when {
                uiState.isLoading -> ScreenMessage("Cargando...")
                uiState.loadError != null -> LoadErrorMessage(uiState.loadError, onRetry = onRetry)
                uiState.entries.isEmpty() -> Text(
                    "Sin accesos registrados.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = HissInk2,
                    modifier = Modifier.testTag("history_empty"),
                )
                else -> AccessLogTable(uiState.entries, uiState.totalEntries, showPatient = true)
            }
        }
    }
}
