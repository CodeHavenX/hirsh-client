package com.cramsan.hirsh.ui.screens.services

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cramsan.hirsh.model.Bed
import com.cramsan.hirsh.model.BedStatus
import com.cramsan.hirsh.model.ClinicalService
import com.cramsan.hirsh.model.ServiceType
import com.cramsan.hirsh.model.toDisplayLabel
import com.cramsan.hirsh.ui.components.AdminOnlyNote
import com.cramsan.hirsh.ui.components.BadgeTone
import com.cramsan.hirsh.ui.components.DataTable
import com.cramsan.hirsh.ui.components.DataTableColumn
import com.cramsan.hirsh.ui.components.EmptyListPrompt
import com.cramsan.hirsh.ui.components.FieldFontSize
import com.cramsan.hirsh.ui.components.FormTextField
import com.cramsan.hirsh.ui.components.LoadErrorMessage
import com.cramsan.hirsh.ui.components.PageHeader
import com.cramsan.hirsh.ui.components.PrimaryButton
import com.cramsan.hirsh.ui.components.RequiredFieldLabel
import com.cramsan.hirsh.ui.components.ScreenMessage
import com.cramsan.hirsh.ui.components.SecondaryButton
import com.cramsan.hirsh.ui.components.SelectField
import com.cramsan.hirsh.ui.components.StatusBadge
import com.cramsan.hirsh.ui.components.TableAction
import com.cramsan.hirsh.ui.components.TableActions
import com.cramsan.hirsh.ui.components.instantDialogProperties
import com.cramsan.hirsh.ui.forms.FormErrorSummary
import com.cramsan.hirsh.ui.forms.revealWhenInvalid
import com.cramsan.hirsh.ui.theme.HissInk2
import com.cramsan.hirsh.ui.theme.HissWarn
import org.koin.compose.viewmodel.koinViewModel

/** [onBack] is null when opened from the menu, with no page to go back to. */
@Composable
fun ServicesScreen(
    onOpenBeds: (serviceId: String) -> Unit,
    onBack: (() -> Unit)? = null,
    viewModel: ServicesViewModel = koinViewModel(),
) {
    val uiState by viewModel.uiState.collectAsState()

    LaunchedEffect(Unit) { viewModel.load() }

    ServicesScreenContent(
        uiState = uiState,
        onBack = onBack,
        onRetry = viewModel::retry,
        onAdd = viewModel::openAddDialog,
        onOpenBeds = { onOpenBeds(it.id) },
        onEdit = viewModel::openEditDialog,
        onDeactivate = viewModel::openDeactivateDialog,
        onReactivate = viewModel::reactivate,
    )

    when (val dialog = uiState.dialog) {
        is ServiceDialog.None -> Unit
        is ServiceDialog.Edit -> EditServiceDialog(dialog, viewModel::onFormChange, viewModel::confirmEdit, viewModel::closeDialog)
        is ServiceDialog.Deactivate -> DeactivateServiceDialog(dialog, viewModel::confirmDeactivate, viewModel::closeDialog)
    }
}

/** All rendering lives here, taking [uiState] as plain data, so `*Previews.kt` never needs a real ViewModel. */
@Composable
internal fun ServicesScreenContent(
    uiState: ServicesUiState,
    onRetry: () -> Unit,
    onAdd: () -> Unit,
    onOpenBeds: (ClinicalService) -> Unit,
    onEdit: (ClinicalService) -> Unit,
    onDeactivate: (ClinicalService) -> Unit,
    onReactivate: (ClinicalService) -> Unit,
    onBack: (() -> Unit)? = null,
) {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp).testTag("screen_scroll_container"),
    ) {
        PageHeader("Servicios y camas", actionGap = 10.dp) {
            onBack?.let {
                SecondaryButton(
                    text = "‹ Volver",
                    onClick = it,
                    modifier = Modifier.testTag("services_back_button"),
                )
            }
            PrimaryButton(text = "+ Agregar servicio", onClick = onAdd, modifier = Modifier.testTag("services_add_button"))
        }
        AdminOnlyNote(modifier = Modifier.padding(vertical = 4.dp))

        uiState.error?.let {
            Text(it, fontSize = 12.sp, color = HissWarn, modifier = Modifier.padding(top = 8.dp).testTag("services_error"))
        }

        Column(modifier = Modifier.padding(top = 12.dp)) {
            when {
                uiState.loadError != null -> LoadErrorMessage(uiState.loadError, onRetry)
                uiState.services.isNotEmpty() -> DataTable(
                    columns = serviceColumns(uiState.beds, onOpenBeds, onEdit, onDeactivate, onReactivate),
                    rows = uiState.services,
                    rowAlpha = { if (it.active) 1f else 0.5f },
                    rowTestTag = { "service_row_${it.code}" },
                )
                uiState.isLoading -> ScreenMessage("Cargando...")
                else -> EmptyListPrompt(
                    title = "Todavia no hay servicios",
                    text = "Agrega los servicios del hospital y sus camas para poder hospitalizar pacientes.",
                    actionText = "+ Agregar servicio",
                    onAction = onAdd,
                    testTag = "services_empty",
                )
            }
        }
    }
}

private fun serviceColumns(
    beds: Map<String, List<Bed>>,
    onOpenBeds: (ClinicalService) -> Unit,
    onEdit: (ClinicalService) -> Unit,
    onDeactivate: (ClinicalService) -> Unit,
    onReactivate: (ClinicalService) -> Unit,
): List<DataTableColumn<ClinicalService>> = listOf(
    DataTableColumn(label = "Servicio", weight = 2f) { service ->
        Text(service.details.name, fontSize = FieldFontSize, fontWeight = FontWeight.SemiBold)
    },
    DataTableColumn(label = "Codigo", weight = 0.9f) { service ->
        Text(service.code, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
    },
    DataTableColumn(label = "Tipo", weight = 1.2f) { service ->
        Text(service.details.type.toDisplayLabel(), fontSize = FieldFontSize)
    },
    DataTableColumn(label = "Camas", weight = 1f) { service -> BedCount(beds[service.id]) },
    DataTableColumn(label = "Estado", weight = 0.8f) { service ->
        StatusBadge(
            text = if (service.active) "Activo" else "Inactivo",
            tone = if (service.active) BadgeTone.Done else BadgeTone.Off,
        )
    },
    DataTableColumn(label = "Acciones", weight = 2f) { service ->
        TableActions(
            if (service.active) {
                listOf(
                    TableAction("Ver camas", "service_beds_${service.code}") { onOpenBeds(service) },
                    TableAction("Editar", "service_edit_${service.code}") { onEdit(service) },
                    TableAction("Desactivar", "service_deactivate_${service.code}", HissWarn) { onDeactivate(service) },
                )
            } else {
                listOf(TableAction("Reactivar", "service_reactivate_${service.code}") { onReactivate(service) })
            },
        )
    },
)

/** Nobody can be admitted without an available bed, so that is what stands out. */
@Composable
private fun BedCount(beds: List<Bed>?) {
    when {
        beds == null -> Text("—", fontSize = FieldFontSize, color = HissInk2)
        beds.isEmpty() -> StatusBadge("Sin camas", BadgeTone.Warn)
        else -> {
            val free = beds.count { it.status == BedStatus.AVAILABLE }
            Text("$free de ${beds.size} libres", fontSize = FieldFontSize, color = if (free == 0) HissWarn else Color.Unspecified)
        }
    }
}

@Composable
private fun EditServiceDialog(
    dialog: ServiceDialog.Edit,
    onFormChange: (ServiceForm) -> Unit,
    onConfirm: () -> Unit,
    onClose: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onClose,
        properties = instantDialogProperties(),
        title = {
            Text(
                dialog.service?.let { "Editar servicio · ${it.details.name}" } ?: "Agregar servicio",
                fontWeight = FontWeight.Bold,
            )
        },
        text = { ServiceFormFields(dialog, onFormChange) },
        confirmButton = {
            Button(onClick = onConfirm, enabled = !dialog.isSaving, modifier = Modifier.testTag("service_confirm_button")) {
                Text(if (dialog.service == null) "Crear servicio" else "Guardar cambios")
            }
        },
        dismissButton = {
            TextButton(onClick = onClose, modifier = Modifier.testTag("service_cancel_button")) { Text("Cancelar") }
        },
    )
}

/** Apart from the dialog so it can be previewed: a dialog's own window can't be captured. */
@Composable
internal fun ServiceFormFields(dialog: ServiceDialog.Edit, onFormChange: (ServiceForm) -> Unit) {
    val form = dialog.form
    val errors = dialog.fieldErrors
    Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
        FormTextField(
            value = form.name,
            onValueChange = { onFormChange(form.copy(name = it)) },
            label = { RequiredFieldLabel("Nombre") },
            placeholder = "Ej: Hospitalizacion Varones",
            error = errors[ServiceField.NAME],
            modifier = Modifier.fillMaxWidth().revealWhenInvalid(errors, ServiceField.NAME).testTag("service_name_field"),
        )
        FormTextField(
            value = form.code,
            onValueChange = { onFormChange(form.copy(code = it.uppercase())) },
            label = { RequiredFieldLabel("Codigo") },
            placeholder = "Ej: HOSP-A",
            readOnly = dialog.service != null,
            error = errors[ServiceField.CODE],
            modifier = Modifier.fillMaxWidth().revealWhenInvalid(errors, ServiceField.CODE).testTag("service_code_field"),
        )
        Hint(if (dialog.service == null) "Corto y unico. No se podra cambiar despues." else "El codigo no se puede cambiar.")
        SelectField(
            label = { RequiredFieldLabel("Tipo") },
            options = ServiceType.entries.map { it.toDisplayLabel() },
            selected = form.type?.toDisplayLabel().orEmpty(),
            onSelect = { label -> onFormChange(form.copy(type = ServiceType.entries.first { it.toDisplayLabel() == label })) },
            testTag = "service_type_field",
            error = errors[ServiceField.TYPE],
            modifier = Modifier.revealWhenInvalid(errors, ServiceField.TYPE),
        )
        FormTextField(
            value = form.location,
            onValueChange = { onFormChange(form.copy(location = it)) },
            label = { Text("Ubicacion (opcional)") },
            placeholder = "Ej: Pabellon 2, segundo piso",
            error = errors[ServiceField.LOCATION],
            modifier = Modifier.fillMaxWidth().revealWhenInvalid(errors, ServiceField.LOCATION).testTag("service_location_field"),
        )
        FormTextField(
            value = form.bedCapacity,
            onValueChange = { onFormChange(form.copy(bedCapacity = it)) },
            label = { Text("Camas autorizadas (opcional)") },
            placeholder = "Ej: 24",
            error = errors[ServiceField.BED_CAPACITY],
            modifier = Modifier.fillMaxWidth().revealWhenInvalid(errors, ServiceField.BED_CAPACITY).testTag("service_capacity_field"),
        )
        Hint("Solo informativo. Las camas se agregan en \"Ver camas\".")
        FormErrorSummary(errors, dialog.error)
    }
}

@Composable
private fun Hint(text: String) {
    Text(text, fontFamily = FontFamily.Monospace, fontSize = 10.sp, color = HissInk2)
}

@Composable
private fun DeactivateServiceDialog(dialog: ServiceDialog.Deactivate, onConfirm: () -> Unit, onClose: () -> Unit) {
    AlertDialog(
        onDismissRequest = onClose,
        properties = instantDialogProperties(),
        title = { Text("Desactivar servicio", fontWeight = FontWeight.Bold) },
        text = {
            Text(
                "¿Desactivar ${dialog.service.details.name}? Ya no se podra elegir al hospitalizar un paciente. " +
                    "Las hospitalizaciones actuales y anteriores se mantienen. " +
                    "Un administrador puede reactivarlo en cualquier momento.",
                fontSize = FieldFontSize,
                color = HissInk2,
            )
        },
        confirmButton = {
            OutlinedButton(
                onClick = onConfirm,
                enabled = !dialog.isSaving,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = HissWarn),
                modifier = Modifier.testTag("service_deactivate_confirm_button"),
            ) { Text("Desactivar") }
        },
        dismissButton = {
            TextButton(onClick = onClose, modifier = Modifier.testTag("service_deactivate_cancel_button")) { Text("Cancelar") }
        },
    )
}
