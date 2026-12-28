package com.cramsan.hirsh.ui.screens.patienthistory

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cramsan.hirsh.repository.ACCESS_LOG_PAGE_SIZE
import com.cramsan.hirsh.ui.components.AccessLogTable
import com.cramsan.hirsh.ui.components.PageHeader
import com.cramsan.hirsh.ui.components.ScreenMessage
import com.cramsan.hirsh.ui.components.SecondaryButton
import com.cramsan.hirsh.ui.theme.HissInk2
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun PatientHistoryScreen(
    patientId: String,
    onBack: () -> Unit,
    viewModel: PatientHistoryViewModel = koinViewModel(),
) {
    val uiState by viewModel.uiState.collectAsState()

    LaunchedEffect(patientId) {
        viewModel.load(patientId)
    }

    PatientHistoryScreenContent(
        uiState = uiState,
        onBack = onBack,
    )
}

/** All rendering lives here, taking [uiState] as plain data, so `*Previews.kt` never needs a real ViewModel. */
@Composable
internal fun PatientHistoryScreenContent(
    uiState: PatientHistoryUiState,
    onBack: () -> Unit,
) {
    val patient = uiState.patient
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp).testTag("screen_scroll_container"),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        when {
            uiState.isLoading -> ScreenMessage("Cargando...")
            patient == null -> ScreenMessage("Paciente no encontrado")
            else -> {
                PageHeader(title = "Registro de accesos · ${patient.fullName}", breadcrumb = "PACIENTES ›") {
                    SecondaryButton(
                        text = "‹ Volver al perfil",
                        onClick = onBack,
                        modifier = Modifier.testTag("history_back_button"),
                    )
                }

                Text("Accesos registrados", fontSize = 16.sp, fontWeight = FontWeight.Bold)

                when {
                    uiState.error == AccessLogError.FORBIDDEN -> HistoryMessage(
                        "No tienes permiso para ver el registro de accesos.",
                        "history_forbidden",
                    )
                    uiState.error == AccessLogError.FAILED -> HistoryMessage(
                        "No se pudo cargar el registro de accesos.",
                        "history_error",
                    )
                    uiState.entries.isEmpty() -> HistoryMessage("Sin accesos registrados.", "history_empty")
                    else -> {
                        if (uiState.totalEntries > uiState.entries.size) TruncatedNote(uiState.totalEntries)
                        AccessLogTable(uiState.entries)
                    }
                }
            }
        }
    }
}

@Composable
private fun TruncatedNote(totalEntries: Long) {
    Text(
        "Mostrando los $ACCESS_LOG_PAGE_SIZE accesos mas recientes de $totalEntries.",
        fontFamily = FontFamily.Monospace,
        fontSize = 11.sp,
        color = HissInk2,
        modifier = Modifier.testTag("history_truncated_note"),
    )
}

@Composable
private fun HistoryMessage(text: String, tag: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = HissInk2, modifier = Modifier.testTag(tag))
}
