package com.cramsan.hirsh.ui.screens.admision

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cramsan.hirsh.model.BedRef
import com.cramsan.hirsh.model.ServiceRef
import com.cramsan.hirsh.model.UserRef
import com.cramsan.hirsh.ui.components.FieldLabel
import com.cramsan.hirsh.ui.components.FieldNotice
import com.cramsan.hirsh.ui.components.FormSectionCaption
import com.cramsan.hirsh.ui.components.FormTextArea
import com.cramsan.hirsh.ui.components.LockedFields
import com.cramsan.hirsh.ui.components.PrimaryButton
import com.cramsan.hirsh.ui.components.RequiredFieldLabel
import com.cramsan.hirsh.ui.components.ScreenHeader
import com.cramsan.hirsh.ui.components.ScreenMessage
import com.cramsan.hirsh.ui.components.SecondaryButton
import com.cramsan.hirsh.ui.components.SelectField
import com.cramsan.hirsh.ui.forms.FormErrorSummary
import com.cramsan.hirsh.ui.forms.GuardUnsavedChanges
import com.cramsan.hirsh.ui.forms.LeaveGuard
import com.cramsan.hirsh.ui.forms.leaveGuard
import com.cramsan.hirsh.ui.forms.revealWhenInvalid
import com.cramsan.hirsh.ui.theme.HissInk2
import org.koin.compose.viewmodel.koinViewModel

/** The onAdd callbacks lead to where the form's missing options are registered; null if this user can't do that. */
@Composable
fun AdmisionScreen(
    patientId: String,
    onAdmitted: (hospitalizationId: String) -> Unit,
    onCancel: () -> Unit,
    onAddServices: (() -> Unit)?,
    onAddBeds: ((serviceId: String) -> Unit)?,
    onAddPhysicians: (() -> Unit)?,
    leaveGuard: LeaveGuard = leaveGuard(),
    viewModel: AdmisionViewModel = koinViewModel(),
) {
    val uiState by viewModel.uiState.collectAsState()

    LaunchedEffect(patientId) {
        viewModel.load(patientId)
    }
    LaunchedEffect(uiState.createdHospitalizationId) {
        uiState.createdHospitalizationId?.let(onAdmitted)
    }

    GuardUnsavedChanges(leaveGuard, uiState.hasUnsavedChanges, onBack = onCancel)

    AdmisionScreenContent(
        uiState = uiState,
        onCancel = { leaveGuard.leave(onCancel) },
        onServicioChange = viewModel::onServicioChange,
        onCamaChange = viewModel::onCamaChange,
        onMedicoResponsableChange = viewModel::onMedicoResponsableChange,
        onMotivoChange = viewModel::onMotivoChange,
        onRegister = viewModel::register,
        onAddServices = onAddServices,
        onAddBeds = onAddBeds,
        onAddPhysicians = onAddPhysicians,
    )
}

/** All rendering lives here, taking [uiState] as plain data, so `*Previews.kt` never needs a real ViewModel. */
@Composable
internal fun AdmisionScreenContent(
    uiState: AdmisionUiState,
    onCancel: () -> Unit,
    onServicioChange: (ServiceRef) -> Unit,
    onCamaChange: (BedRef) -> Unit,
    onMedicoResponsableChange: (UserRef) -> Unit,
    onMotivoChange: (String) -> Unit,
    onRegister: () -> Unit,
    onAddServices: (() -> Unit)?,
    onAddBeds: ((serviceId: String) -> Unit)?,
    onAddPhysicians: (() -> Unit)?,
) {
    val patient = uiState.patient
    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp).testTag("screen_scroll_container")) {
        when {
            uiState.isLoading -> ScreenMessage("Cargando...")
            patient == null -> ScreenMessage("Paciente no encontrado")
            else -> LockedFields(uiState.isSaving) {
                AdmisionForm(
                    uiState = uiState,
                    patientName = patient.fullName,
                    onCancel = onCancel,
                    onServicioChange = onServicioChange,
                    onCamaChange = onCamaChange,
                    onMedicoResponsableChange = onMedicoResponsableChange,
                    onMotivoChange = onMotivoChange,
                    onRegister = onRegister,
                    onAddServices = onAddServices,
                    onAddBeds = onAddBeds,
                    onAddPhysicians = onAddPhysicians,
                )
            }
        }
    }
}

@Composable
private fun AdmisionForm(
    uiState: AdmisionUiState,
    patientName: String,
    onCancel: () -> Unit,
    onServicioChange: (ServiceRef) -> Unit,
    onCamaChange: (BedRef) -> Unit,
    onMedicoResponsableChange: (UserRef) -> Unit,
    onMotivoChange: (String) -> Unit,
    onRegister: () -> Unit,
    onAddServices: (() -> Unit)?,
    onAddBeds: ((serviceId: String) -> Unit)?,
    onAddPhysicians: (() -> Unit)?,
) {
    Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
        ScreenHeader(breadcrumb = "PACIENTES › HOSPITALIZACIONES ›", title = "Nueva hospitalizacion · $patientName")

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(28.dp)) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                FormSectionCaption("Datos de ingreso")
                SelectField(
                    label = { RequiredFieldLabel("Servicio") },
                    options = uiState.services.map { it.name },
                    selected = uiState.service?.name.orEmpty(),
                    onSelect = { name -> uiState.services.firstOrNull { it.name == name }?.let(onServicioChange) },
                    testTag = "admision_servicio_field",
                    error = uiState.fieldErrors[AdmisionField.SERVICE],
                    modifier = Modifier.revealWhenInvalid(uiState.fieldErrors, AdmisionField.SERVICE),
                    enabled = !uiState.hasNoServices,
                )
                if (uiState.hasNoServices) {
                    MissingOptionsNotice(
                        text = "Todavia no hay servicios registrados.",
                        request = "Pide a un administrador que los agregue.",
                        linkText = "Agregar servicios",
                        onFix = onAddServices,
                        testTag = "admision_no_services",
                    )
                }
                BedPicker(uiState = uiState, onCamaChange = onCamaChange, onAddBeds = onAddBeds)
                SelectField(
                    label = { RequiredFieldLabel("Medico responsable") },
                    options = uiState.physicians.map { it.fullName },
                    selected = uiState.attendingPhysician?.fullName.orEmpty(),
                    onSelect = { name -> uiState.physicians.firstOrNull { it.fullName == name }?.let(onMedicoResponsableChange) },
                    testTag = "admision_medico_field",
                    error = uiState.fieldErrors[AdmisionField.PHYSICIAN],
                    modifier = Modifier.revealWhenInvalid(uiState.fieldErrors, AdmisionField.PHYSICIAN),
                    enabled = !uiState.hasNoPhysicians,
                )
                if (uiState.hasNoPhysicians) {
                    MissingOptionsNotice(
                        text = "Todavia no hay medicos registrados.",
                        request = "Pide a un administrador que cree sus cuentas.",
                        // The role is named as the accounts screen shows it.
                        instructions = "Crea una cuenta con el rol Attending Physician.",
                        linkText = "Ir a Cuentas",
                        onFix = onAddPhysicians,
                        testTag = "admision_no_physicians",
                    )
                }
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                FormSectionCaption("Motivo de ingreso")
                FormTextArea(
                    value = uiState.motivo,
                    onValueChange = onMotivoChange,
                    label = { FieldLabel("Motivo (opcional)") },
                    placeholder = "Ej: Sintomas respiratorios, heteroagresividad, control de hipertension...",
                    minLines = 4,
                    modifier = Modifier.fillMaxWidth().testTag("admision_motivo_field"),
                )
                Text(
                    "El detalle completo (antecedentes, examen, diagnostico) se documenta en la Historia " +
                        "Clinica de la hospitalizacion.",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    color = HissInk2,
                )
            }
        }

        if (uiState.error == null && uiState.hasActiveHospitalization) {
            Text(
                "El paciente ya tiene una hospitalizacion activa. Dale de alta antes de registrar otra.",
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.testTag("admision_active_stay_notice"),
            )
        } else {
            FormErrorSummary(uiState.fieldErrors, uiState.error)
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            SecondaryButton(
                text = "Cancelar",
                onClick = onCancel,
                enabled = !uiState.isSaving,
                modifier = Modifier.testTag("admision_cancel_button"),
            )
            PrimaryButton(
                text = "Admitir paciente",
                onClick = onRegister,
                enabled = !uiState.isSaving && !uiState.hasActiveHospitalization &&
                    !uiState.hasNoServices && !uiState.hasNoPhysicians,
                modifier = Modifier.padding(start = 10.dp).testTag("admision_submit_button"),
            )
        }
    }
}

/**
 * A select rather than the mock's free-text bed number: the backend admits into a bed by id, and
 * only into an available bed of the chosen service.
 */
@Composable
private fun BedPicker(uiState: AdmisionUiState, onCamaChange: (BedRef) -> Unit, onAddBeds: ((serviceId: String) -> Unit)?) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        SelectField(
            label = { RequiredFieldLabel("Cama") },
            options = uiState.beds.map { it.number },
            selected = uiState.bed?.number.orEmpty(),
            onSelect = { number -> uiState.beds.firstOrNull { it.number == number }?.let(onCamaChange) },
            testTag = "admision_cama_field",
            error = uiState.fieldErrors[AdmisionField.BED],
            modifier = Modifier.revealWhenInvalid(uiState.fieldErrors, AdmisionField.BED),
            enabled = uiState.beds.isNotEmpty(),
        )
        val service = uiState.service
        when {
            service == null -> BedHint("Elige primero el servicio")
            uiState.isLoadingBeds -> BedHint("Cargando camas...")
            uiState.registeredBeds == 0 -> MissingOptionsNotice(
                text = "Este servicio no tiene camas registradas.",
                request = "Elige otro o pide a un administrador que las agregue.",
                linkText = "Agregar camas",
                onFix = onAddBeds?.let { { it(service.id) } },
                testTag = "admision_no_beds",
            )
            uiState.registeredBeds != null && uiState.beds.isEmpty() -> FieldNotice(
                text = "Todas las camas de este servicio estan ocupadas o fuera de uso. Elige otro servicio.",
                testTag = "admision_beds_taken",
            )
        }
    }
}

@Composable
private fun BedHint(text: String) {
    Text(text, fontFamily = FontFamily.Monospace, fontSize = 10.sp, color = HissInk2)
}

/** [onFix] is null for whoever can't fix it, who is told what to ask for instead. */
@Composable
private fun MissingOptionsNotice(
    text: String,
    request: String,
    linkText: String,
    onFix: (() -> Unit)?,
    testTag: String,
    instructions: String? = null,
) {
    if (onFix == null) {
        FieldNotice(text = "$text $request", testTag = testTag)
    } else {
        FieldNotice(text = listOfNotNull(text, instructions).joinToString(" "), testTag = testTag, linkText = linkText, onLinkClick = onFix)
    }
}
