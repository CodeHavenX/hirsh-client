package com.cramsan.hirsh.ui.screens.patienthistory

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cramsan.hirsh.ui.components.AccessLogTable
import com.cramsan.hirsh.ui.components.ScreenHeader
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
    Column(modifier = Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
        when {
            uiState.isLoading -> ScreenMessage("Cargando...")
            patient == null -> ScreenMessage("Paciente no encontrado")
            else -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ScreenHeader(breadcrumb = "PACIENTES ›", title = "Registro de accesos · ${patient.fullName}")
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
                    else -> AccessLogTable(uiState.entries, uiState.totalEntries)
                }
            }
        }
    }
}

@Composable
private fun HistoryMessage(text: String, tag: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = HissInk2, modifier = Modifier.testTag(tag))
}
