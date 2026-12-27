package com.cramsan.hirsh.ui.screens.servicebeds

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cramsan.hirsh.model.Bed
import com.cramsan.hirsh.model.BedStatus
import com.cramsan.hirsh.model.ClinicalService
import com.cramsan.hirsh.model.toDisplayLabel
import com.cramsan.hirsh.ui.components.BadgeTone
import com.cramsan.hirsh.ui.components.Chip
import com.cramsan.hirsh.ui.components.DataTable
import com.cramsan.hirsh.ui.components.DataTableColumn
import com.cramsan.hirsh.ui.components.EmptyListPrompt
import com.cramsan.hirsh.ui.components.FieldFontSize
import com.cramsan.hirsh.ui.components.FormTextField
import com.cramsan.hirsh.ui.components.LoadErrorMessage
import com.cramsan.hirsh.ui.components.PrimaryButton
import com.cramsan.hirsh.ui.components.RequiredFieldLabel
import com.cramsan.hirsh.ui.components.ScreenHeader
import com.cramsan.hirsh.ui.components.ScreenMessage
import com.cramsan.hirsh.ui.components.SecondaryButton
import com.cramsan.hirsh.ui.components.StatusBadge
import com.cramsan.hirsh.ui.components.TableAction
import com.cramsan.hirsh.ui.components.TableActions
import com.cramsan.hirsh.ui.theme.HissInk2
import com.cramsan.hirsh.ui.theme.HissWarn
import com.cramsan.hirsh.util.formatDate
import org.koin.compose.viewmodel.koinViewModel

private const val PREVIEWED_NUMBERS = 6

@Composable
fun ServiceBedsScreen(
    serviceId: String,
    onBack: () -> Unit,
    viewModel: ServiceBedsViewModel = koinViewModel(),
) {
    val uiState by viewModel.uiState.collectAsState()

    LaunchedEffect(serviceId) { viewModel.load(serviceId) }

    ServiceBedsScreenContent(
        uiState = uiState,
        onBack = onBack,
        onRetry = viewModel::retry,
        onAdd = viewModel::openAddDialog,
        onSetStatus = viewModel::setStatus,
    )

    uiState.dialog?.let {
        AddBedsDialogView(it, viewModel::onNumbersChange, viewModel::confirmAdd, viewModel::closeDialog)
    }
}

/** All rendering lives here, taking [uiState] as plain data, so `*Previews.kt` never needs a real ViewModel. */
@Composable
internal fun ServiceBedsScreenContent(
    uiState: ServiceBedsUiState,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onAdd: () -> Unit,
    onSetStatus: (Bed, BedStatus) -> Unit,
) {
    val service = uiState.service
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp).testTag("screen_scroll_container"),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        when {
            uiState.loadError != null -> LoadErrorMessage(uiState.loadError, onRetry)
            uiState.isLoading -> ScreenMessage("Cargando...")
            service == null -> ScreenMessage("Servicio no encontrado")
            else -> {
                ServiceHeader(service, onBack, onAdd)
                uiState.error?.let {
                    Text(it, fontSize = 12.sp, color = HissWarn, modifier = Modifier.testTag("service_beds_error"))
                }
                if (uiState.beds.isEmpty()) {
                    EmptyListPrompt(
                        title = "Este servicio no tiene camas",
                        text = "Agrega al menos una para poder hospitalizar pacientes aqui.",
                        actionText = "+ Agregar camas",
                        onAction = onAdd,
                        testTag = "service_beds_empty",
                    )
                } else {
                    BedTotals(uiState.beds)
                    DataTable(
                        columns = bedColumns(onSetStatus),
                        rows = uiState.beds,
                        rowTestTag = { "bed_row_${it.number}" },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ServiceHeader(service: ClinicalService, onBack: () -> Unit, onAdd: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        ScreenHeader(breadcrumb = "SERVICIOS Y CAMAS ›", title = service.details.name, modifier = Modifier.weight(1f))
        SecondaryButton(text = "‹ Volver", onClick = onBack, modifier = Modifier.testTag("service_beds_back_button"))
        PrimaryButton(text = "+ Agregar camas", onClick = onAdd, modifier = Modifier.testTag("service_beds_add_button"))
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Chip(service.code)
        Chip(service.details.type.toDisplayLabel())
        if (service.details.location.isNotBlank()) Chip(service.details.location)
        service.details.bedCapacity?.let { Chip("Camas autorizadas: $it") }
    }
}

@Composable
private fun BedTotals(beds: List<Bed>) {
    fun count(status: BedStatus) = beds.count { it.status == status }
    Text(
        "Total ${beds.size} · Disponibles ${count(BedStatus.AVAILABLE)} · Ocupadas ${count(BedStatus.OCCUPIED)} · " +
            "Reservadas ${count(BedStatus.RESERVED)} · Mantenimiento ${count(BedStatus.MAINTENANCE)}",
        fontFamily = FontFamily.Monospace,
        fontSize = 11.sp,
        color = HissInk2,
    )
}

private fun bedColumns(onSetStatus: (Bed, BedStatus) -> Unit): List<DataTableColumn<Bed>> = listOf(
    DataTableColumn(label = "Cama", weight = 0.7f) { bed ->
        Text(bed.number, fontSize = FieldFontSize, fontWeight = FontWeight.SemiBold)
    },
    DataTableColumn(label = "Estado", weight = 1f) { bed -> StatusBadge(bed.status.toDisplayLabel(), bed.status.tone()) },
    DataTableColumn(label = "Paciente", weight = 2f) { bed ->
        val occupant = bed.occupant
        if (occupant == null) {
            Text("—", fontSize = FieldFontSize)
        } else {
            Column {
                Text(occupant.patientName, fontSize = FieldFontSize)
                Text("desde ${formatDate(occupant.since)}", fontFamily = FontFamily.Monospace, fontSize = 11.sp, color = HissInk2)
            }
        }
    },
    DataTableColumn(label = "Acciones", weight = 2f) { bed ->
        fun action(text: String, status: BedStatus) =
            TableAction(text, "bed_${status.name.lowercase()}_${bed.number}") { onSetStatus(bed, status) }
        when (bed.status) {
            BedStatus.AVAILABLE -> TableActions(
                listOf(action("Reservar", BedStatus.RESERVED), action("Poner en mantenimiento", BedStatus.MAINTENANCE)),
            )
            BedStatus.RESERVED -> TableActions(
                listOf(action("Quitar reserva", BedStatus.AVAILABLE), action("Poner en mantenimiento", BedStatus.MAINTENANCE)),
            )
            BedStatus.MAINTENANCE -> TableActions(listOf(action("Habilitar", BedStatus.AVAILABLE)))
            BedStatus.OCCUPIED -> Text("Se libera con el alta", fontSize = FieldFontSize, color = HissInk2)
        }
    },
)

private fun BedStatus.tone(): BadgeTone = when (this) {
    BedStatus.AVAILABLE -> BadgeTone.Done
    BedStatus.OCCUPIED -> BadgeTone.Neutral
    BedStatus.RESERVED -> BadgeTone.Progress
    BedStatus.MAINTENANCE -> BadgeTone.Off
}

@Composable
private fun AddBedsDialogView(
    dialog: AddBedsDialog,
    onNumbersChange: (String) -> Unit,
    onConfirm: () -> Unit,
    onClose: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Agregar camas", fontWeight = FontWeight.Bold) },
        text = { AddBedsForm(dialog, onNumbersChange, onConfirm) },
        confirmButton = {
            Button(onClick = onConfirm, enabled = !dialog.isSaving, modifier = Modifier.testTag("beds_confirm_button")) {
                Text(if (dialog.isSaving) "Agregando..." else "Agregar")
            }
        },
        dismissButton = {
            TextButton(onClick = onClose, enabled = !dialog.isSaving, modifier = Modifier.testTag("beds_cancel_button")) {
                Text("Cancelar")
            }
        },
    )
}

/** Apart from the dialog so it can be previewed: a dialog's own window can't be captured. */
@Composable
internal fun AddBedsForm(dialog: AddBedsDialog, onNumbersChange: (String) -> Unit, onConfirm: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        FormTextField(
            value = dialog.numbers,
            onValueChange = onNumbersChange,
            label = { RequiredFieldLabel("Numeros de cama") },
            placeholder = "Ej: 01-12",
            enabled = !dialog.isSaving,
            error = dialog.fieldError,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { onConfirm() }),
            modifier = Modifier.fillMaxWidth().testTag("beds_numbers_field"),
        )
        Text(
            "Una cama (A-12), varias (01, 02, 05) o un rango (01-12).",
            fontFamily = FontFamily.Monospace,
            fontSize = 10.sp,
            color = HissInk2,
        )
        val numbers = parseBedNumbers(dialog.numbers).orEmpty()
        if (numbers.size > 1 && dialog.fieldError == null) {
            val shown = if (numbers.size > PREVIEWED_NUMBERS) {
                "${numbers.take(PREVIEWED_NUMBERS / 2).joinToString(", ")} ... ${numbers.last()}"
            } else {
                numbers.joinToString(", ")
            }
            Text("Se agregaran ${numbers.size} camas: $shown", fontSize = FieldFontSize)
        }
        Text("Revisa los numeros: una cama no se puede borrar ni renombrar despues.", fontSize = 12.sp, color = HissInk2)
        dialog.error?.let {
            Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.testTag("beds_add_error"))
        }
    }
}
