package com.cramsan.hirsh.ui.screens.patientlist

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cramsan.hirsh.model.Patient
import com.cramsan.hirsh.model.calculateAge
import com.cramsan.hirsh.ui.components.DataTable
import com.cramsan.hirsh.ui.components.DataTableColumn
import com.cramsan.hirsh.ui.components.EmptyBox
import com.cramsan.hirsh.ui.components.LoadError
import com.cramsan.hirsh.ui.components.LoadErrorMessage
import com.cramsan.hirsh.ui.components.NARROW_LAYOUT_WIDTH
import com.cramsan.hirsh.ui.components.PrimaryButton
import com.cramsan.hirsh.ui.components.ScreenMessage
import com.cramsan.hirsh.ui.components.ScreenTitle
import com.cramsan.hirsh.ui.theme.HissInk2
import com.cramsan.hirsh.ui.theme.HissRadiusDefault
import hirsh_client.composeapp.generated.resources.Res
import hirsh_client.composeapp.generated.resources.search
import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.todayIn
import org.jetbrains.compose.resources.painterResource
import org.koin.compose.viewmodel.koinViewModel

private val CellFontSize = 13.sp

@OptIn(ExperimentalTime::class)
@Composable
fun PatientListScreen(
    onPatientSelected: (patientId: String) -> Unit,
    onRegisterPatient: (() -> Unit)?,
    viewModel: PatientListViewModel = koinViewModel(),
) {
    val uiState by viewModel.uiState.collectAsState()

    PatientListScreenContent(
        uiState = uiState,
        onPatientSelected = onPatientSelected,
        onRegisterPatient = onRegisterPatient,
        onQueryChange = viewModel::onQueryChange,
        onRetry = viewModel::retry,
        onRetrySearch = viewModel::retrySearch,
    )
}

/** All rendering lives here, taking [uiState] as plain data, so `*Previews.kt` never needs a real ViewModel. */
@OptIn(ExperimentalTime::class)
@Composable
internal fun PatientListScreenContent(
    uiState: PatientListUiState,
    onPatientSelected: (patientId: String) -> Unit,
    onRegisterPatient: (() -> Unit)?,
    onQueryChange: (String) -> Unit,
    onRetry: () -> Unit,
    onRetrySearch: () -> Unit,
) {
    val today = Clock.System.todayIn(TimeZone.currentSystemDefault())

    Column(modifier = Modifier.fillMaxSize().padding(24.dp)) {
        PatientListHeader(uiState, onRegisterPatient, onQueryChange)

        Column(
            modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(top = 16.dp).testTag("screen_scroll_container"),
        ) {
            when {
                uiState.loadError != null -> LoadErrorMessage(uiState.loadError, onRetry = onRetry)
                uiState.isLoading -> ScreenMessage("Cargando...")
                uiState.hasNoMatches -> EmptyBox("Ningun paciente coincide con \"${uiState.query.trim()}\".")
                else -> {
                    uiState.incompleteSearch?.let { IncompleteSearchNotice(it, onRetry = onRetrySearch) }
                    DataTable(
                        columns = patientColumns(today = today),
                        rows = uiState.patients,
                        onRowClick = { patient -> onPatientSelected(patient.id) },
                        rowTestTag = { patient -> "patient_row_${patient.id}" },
                    )
                }
            }
        }
    }
}

/** Above the matches, as someone who doesn't see the patient among them could register them again. */
@Composable
private fun IncompleteSearchNotice(error: LoadError, onRetry: () -> Unit) {
    Column(modifier = Modifier.padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Pueden faltar pacientes: la busqueda no se completo.", fontSize = CellFontSize, fontWeight = FontWeight.SemiBold)
        LoadErrorMessage(error, onRetry = onRetry)
    }
}

/** The search field takes a line of its own where there is no room for it between title and button. */
@Composable
private fun PatientListHeader(uiState: PatientListUiState, onRegisterPatient: (() -> Unit)?, onQueryChange: (String) -> Unit) {
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        if (maxWidth < NARROW_LAYOUT_WIDTH) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TitleAndCount(uiState.patients.size, modifier = Modifier.weight(1f))
                    onRegisterPatient?.let { RegisterButton(onClick = it) }
                }
                SearchField(uiState.query, onQueryChange, modifier = Modifier.fillMaxWidth())
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TitleAndCount(uiState.patients.size)
                SearchField(uiState.query, onQueryChange, modifier = Modifier.width(320.dp).padding(start = 24.dp))
                Spacer(modifier = Modifier.weight(1f))
                onRegisterPatient?.let { RegisterButton(onClick = it) }
            }
        }
    }
}

@Composable
private fun TitleAndCount(count: Int, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        ScreenTitle("Pacientes")
        Text("$count activos", fontFamily = FontFamily.Monospace, fontSize = 11.sp, color = HissInk2)
    }
}

@Composable
private fun SearchField(query: String, onQueryChange: (String) -> Unit, modifier: Modifier) {
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        placeholder = {
            Text(
                "Buscar paciente por nombre o DNI...",
                fontSize = CellFontSize,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        leadingIcon = { Icon(painterResource(Res.drawable.search), contentDescription = null, tint = HissInk2, modifier = Modifier.size(18.dp)) },
        shape = RoundedCornerShape(HissRadiusDefault),
        singleLine = true,
        modifier = modifier.testTag("patient_search_field"),
    )
}

@Composable
private fun RegisterButton(onClick: () -> Unit) {
    PrimaryButton(text = "+ Registrar paciente", onClick = onClick, modifier = Modifier.testTag("patient_register_button"))
}

// "Medico"/"Ult. ingreso" columns are gone (HISS-621): neither has any equivalent on the
// backend's PatientResponse -- that's episode/admission data, not patient demographics -- and
// displaying permanently-fake placeholder data once this model claims to match the real
// contract would be dishonest. A deliberate divergence from prototype/patients.html.
private fun patientColumns(today: LocalDate): List<DataTableColumn<Patient>> = listOf(
    DataTableColumn(label = "HCL", weight = 0.7f) { patient -> Text(patient.medicalRecordNumber, fontSize = CellFontSize) },
    DataTableColumn(label = "Nombre", weight = 2f) { patient ->
        Text(patient.fullName, fontSize = CellFontSize, fontWeight = FontWeight.SemiBold)
    },
    DataTableColumn(label = "F. Nacimiento", weight = 1f) { patient -> Text(patient.birthDate, fontSize = CellFontSize) },
    DataTableColumn(label = "Edad", weight = 0.5f) { patient ->
        Text(calculateAge(patient.birthDate, today).toString(), fontSize = CellFontSize)
    },
    DataTableColumn(label = "Telefono", weight = 1f) { patient -> Text(patient.phone, fontSize = CellFontSize) },
    DataTableColumn(label = "", weight = 0.2f) { Text("›", fontSize = CellFontSize, color = HissInk2) },
)
