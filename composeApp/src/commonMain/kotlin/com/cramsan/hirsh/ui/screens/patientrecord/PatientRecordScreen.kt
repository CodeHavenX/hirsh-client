package com.cramsan.hirsh.ui.screens.patientrecord

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cramsan.hirsh.model.ActiveTreatment
import com.cramsan.hirsh.model.Hospitalizacion
import com.cramsan.hirsh.model.Patient
import com.cramsan.hirsh.model.calculateAge
import com.cramsan.hirsh.model.physicianName
import com.cramsan.hirsh.model.serviceName
import com.cramsan.hirsh.model.toDisplayLabel
import com.cramsan.hirsh.ui.components.ActiveTreatmentsPanel
import com.cramsan.hirsh.ui.components.AllergyList
import com.cramsan.hirsh.ui.components.BadgeTone
import com.cramsan.hirsh.ui.components.EpisodeStatusBadge
import com.cramsan.hirsh.ui.components.HissCard
import com.cramsan.hirsh.ui.components.InitialsAvatar
import com.cramsan.hirsh.ui.components.KeyValueRow
import com.cramsan.hirsh.ui.components.LoadErrorMessage
import com.cramsan.hirsh.ui.components.PrimaryButton
import com.cramsan.hirsh.ui.components.ScreenMessage
import com.cramsan.hirsh.ui.components.ScreenTitle
import com.cramsan.hirsh.ui.components.SecondaryButton
import com.cramsan.hirsh.ui.components.StatusBadge
import com.cramsan.hirsh.ui.components.SuspendTreatmentDialog
import com.cramsan.hirsh.ui.components.VisitCard
import com.cramsan.hirsh.ui.theme.HissAccent
import com.cramsan.hirsh.ui.theme.HissFaint
import com.cramsan.hirsh.ui.theme.HissInk2
import com.cramsan.hirsh.ui.theme.HissRadiusDefault
import com.cramsan.hirsh.util.formatDate
import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.todayIn
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun PatientRecordScreen(
    patientId: String,
    onEditProfile: () -> Unit,
    onNewHospitalization: () -> Unit,
    onHospitalizationSelected: (hospId: String) -> Unit,
    onViewHistory: (() -> Unit)?,
    viewModel: PatientRecordViewModel = koinViewModel(),
) {
    val uiState by viewModel.uiState.collectAsState()

    LaunchedEffect(patientId) {
        viewModel.load(patientId)
    }

    PatientRecordScreenContent(
        uiState = uiState,
        onEditProfile = onEditProfile,
        onNewHospitalization = onNewHospitalization,
        onHospitalizationSelected = onHospitalizationSelected,
        onViewHistory = onViewHistory,
        onRetry = viewModel::retry,
        onSuspendTreatment = viewModel::openSuspension,
        onSuspensionReasonChange = viewModel::onSuspensionReasonChange,
        onConfirmSuspension = viewModel::confirmSuspension,
        onDismissSuspension = viewModel::dismissSuspension,
    )
}

/** All rendering lives here, taking [uiState] as plain data, so `*Previews.kt` never needs a real ViewModel. */
/** Below this the header and the two columns stack, as HospitalizationScreen's header does. */
private val NARROW_LAYOUT_WIDTH = 600.dp

@OptIn(ExperimentalTime::class)
@Composable
internal fun PatientRecordScreenContent(
    uiState: PatientRecordUiState,
    onEditProfile: () -> Unit,
    onNewHospitalization: () -> Unit,
    onHospitalizationSelected: (hospId: String) -> Unit,
    onViewHistory: (() -> Unit)?,
    onRetry: () -> Unit,
    onSuspendTreatment: (ActiveTreatment) -> Unit = {},
    onSuspensionReasonChange: (String) -> Unit = {},
    onConfirmSuspension: () -> Unit = {},
    onDismissSuspension: () -> Unit = {},
) {
    val today = Clock.System.todayIn(TimeZone.currentSystemDefault())
    val patient = uiState.patient
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val narrow = maxWidth < NARROW_LAYOUT_WIDTH
        Column(modifier = Modifier.fillMaxSize().padding(24.dp)) {
            when {
                uiState.isLoading -> ScreenMessage("Cargando...")
                uiState.loadError != null -> LoadErrorMessage(uiState.loadError, onRetry = onRetry)
                patient == null -> ScreenMessage("Paciente no encontrado")
                else -> {
                    RecordHeader(
                        patient = patient,
                        narrow = narrow,
                        onEditProfile = onEditProfile.takeIf { uiState.canEdit },
                        canAdmit = uiState.canAdmit,
                        onNewHospitalization = onNewHospitalization,
                    )
                    val body = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())
                        .padding(top = 24.dp).testTag("screen_scroll_container")
                    val sections = @Composable {
                        HospitalizationsSection(
                            hospitalizations = uiState.hospitalizations,
                            canAdmit = uiState.canAdmit,
                            onHospitalizationSelected = onHospitalizationSelected,
                        )
                        ActiveTreatmentsPanel(
                            section = uiState.treatments,
                            onSuspend = onSuspendTreatment.takeIf { uiState.canSuspendTreatments },
                            modifier = Modifier.padding(top = 24.dp),
                        )
                    }
                    if (narrow) {
                        Column(modifier = body, verticalArrangement = Arrangement.spacedBy(24.dp)) {
                            ProfileCard(patient = patient, today = today, onViewHistory = onViewHistory, modifier = Modifier.fillMaxWidth())
                            Column { sections() }
                        }
                    } else {
                        Row(modifier = body, horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                            ProfileCard(patient = patient, today = today, onViewHistory = onViewHistory, modifier = Modifier.width(280.dp))
                            Column(modifier = Modifier.weight(1f)) { sections() }
                        }
                    }
                    uiState.suspension?.let {
                        SuspendTreatmentDialog(
                            suspension = it,
                            onReasonChange = onSuspensionReasonChange,
                            onConfirm = onConfirmSuspension,
                            onDismiss = onDismissSuspension,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RecordHeader(
    patient: Patient,
    narrow: Boolean,
    onEditProfile: (() -> Unit)?,
    canAdmit: Boolean,
    onNewHospitalization: () -> Unit,
) {
    val title = @Composable {
        ScreenTitle(patient.fullName)
    }
    val actions = @Composable {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (onEditProfile != null) {
                SecondaryButton(
                    text = "Editar perfil",
                    onClick = onEditProfile,
                    modifier = Modifier.testTag("record_edit_button"),
                )
            }
            if (canAdmit) {
                PrimaryButton(
                    text = "+ Nueva hospitalizacion",
                    onClick = onNewHospitalization,
                    modifier = Modifier.testTag("record_new_hospitalization_button"),
                )
            }
        }
    }
    if (narrow) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            title()
            actions()
        }
    } else {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            title()
            actions()
        }
    }
}

@Composable
private fun ProfileCard(
    patient: Patient,
    today: LocalDate,
    onViewHistory: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    HissCard(modifier = modifier) {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                InitialsAvatar(patient.fullName)
                Column(modifier = Modifier.padding(start = 12.dp)) {
                    Text(patient.fullName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Text(patient.medicalRecordNumber, fontFamily = FontFamily.Monospace, fontSize = 11.sp, color = HissInk2)
                }
            }
            KeyValueRow("DNI", patient.documentNumber)
            KeyValueRow("Fecha nacimiento", patient.birthDate)
            KeyValueRow("Edad", "${calculateAge(patient.birthDate, today)} anos")
            KeyValueRow("Sexo", patient.sex.toDisplayLabel())
            KeyValueRow("Telefono", patient.phone)
            KeyValueRow("Grupo sanguineo", patient.bloodType)
            // The mock's single warn/off badge (record.html's renderKV('Alergias', ...)) stays as the
            // row's summary; each recorded allergy is listed under it read-only (HISS-623) --
            // adding/editing/removing happens on EditPatientScreen.
            KeyValueRow("Alergias") {
                if (patient.allergies.isEmpty()) {
                    StatusBadge(text = "Ninguna", tone = BadgeTone.Off)
                } else {
                    val count = patient.allergies.size
                    StatusBadge(text = if (count == 1) "1 registrada" else "$count registradas", tone = BadgeTone.Warn)
                }
            }
            if (patient.allergies.isNotEmpty()) {
                AllergyList(allergies = patient.allergies, modifier = Modifier.testTag("record_allergy_list"))
            }
            // Only sessions with AUDIT_READ get a callback (see AppNavHost) -- the access trail's
            // endpoint 403s for everyone else. The prototype's "Ultima edicion" line is gone: the
            // backend keeps no per-edit author/time to fill it from (HISS-624).
            if (onViewHistory != null) {
                Column(
                    modifier = Modifier.fillMaxWidth().dashedTopBorder(HissFaint).padding(top = 8.dp),
                ) {
                    Text(
                        "Ver registro de accesos ›",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        color = HissAccent,
                        modifier = Modifier.clickable(onClick = onViewHistory).testTag("record_history_link"),
                    )
                }
            }
        }
    }
}

@Composable
private fun HospitalizationsSection(
    hospitalizations: List<Hospitalizacion>,
    canAdmit: Boolean,
    onHospitalizationSelected: (hospId: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
            Text("Hospitalizaciones", fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Text(
                "${hospitalizations.size} hospitalizaciones",
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                color = HissInk2,
            )
        }
        if (hospitalizations.isEmpty()) {
            Text(
                "Sin hospitalizaciones registradas." + if (canAdmit) " Inicie una nueva hospitalizacion." else "",
                style = MaterialTheme.typography.bodyMedium,
                color = HissInk2,
                modifier = Modifier.padding(top = 12.dp),
            )
        } else {
            Column(modifier = Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                hospitalizations.forEachIndexed { index, hospitalization ->
                    VisitCard(
                        title = hospitalization.serviceName,
                        meta = "${formatDate(hospitalization.startDate)} – " +
                            "${hospitalization.endDate?.let { formatDate(it) } ?: "En curso"} · ${hospitalization.physicianName}",
                        summary = hospitalization.admissionReason ?: "—",
                        active = index == 0,
                        onClick = { onHospitalizationSelected(hospitalization.id) },
                        trailing = { EpisodeStatusBadge(hospitalization.status) },
                        modifier = Modifier.testTag("hosp_card_${hospitalization.id}"),
                    )
                }
            }
        }
    }
}

/** Mirrors the dashed-stroke technique in [StatusBadge] -- `.audit`'s `border-top: 1px dashed var(--faint)`. */
private fun Modifier.dashedTopBorder(color: Color): Modifier = drawBehind {
    drawLine(
        color = color,
        start = Offset(0f, 0f),
        end = Offset(size.width, 0f),
        strokeWidth = 1.dp.toPx(),
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 3.dp.toPx())),
    )
}
