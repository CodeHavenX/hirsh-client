package com.cramsan.hirsh.ui.screens.evolucionnew

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cramsan.hirsh.model.Allergy
import com.cramsan.hirsh.model.Drug
import com.cramsan.hirsh.model.RouteOfAdministration
import com.cramsan.hirsh.model.bySeverity
import com.cramsan.hirsh.model.toDisplayLabel
import com.cramsan.hirsh.ui.components.AllergyList
import com.cramsan.hirsh.ui.components.FieldFontSize
import com.cramsan.hirsh.ui.components.FieldLabel
import com.cramsan.hirsh.ui.components.FormTextField
import com.cramsan.hirsh.ui.components.LoadErrorMessage
import com.cramsan.hirsh.ui.components.SelectField
import com.cramsan.hirsh.ui.components.fieldShape
import com.cramsan.hirsh.ui.components.fieldsLocked
import com.cramsan.hirsh.ui.forms.FormErrors
import com.cramsan.hirsh.ui.forms.revealWhenInvalid
import com.cramsan.hirsh.ui.theme.HissFaint
import com.cramsan.hirsh.ui.theme.HissInk2
import com.cramsan.hirsh.ui.theme.HissWarn
import com.cramsan.hirsh.ui.theme.HissWarnWash

/** What the prescription rows can ask of [NuevaEvolucionViewModel]; previews leave them as no-ops. */
internal class PrescriptionCallbacks(
    val onAdd: () -> Unit = {},
    val onRemove: (Int) -> Unit = {},
    val onQueryChange: (Int, String) -> Unit = { _, _ -> },
    val onRetrySearch: () -> Unit = {},
    val onDrugSelected: (Int, Drug) -> Unit = { _, _ -> },
    val onDrugCleared: (Int) -> Unit = {},
    val onDoseChange: (Int, String) -> Unit = { _, _ -> },
    val onFrequencyChange: (Int, String) -> Unit = { _, _ -> },
    val onRouteChange: (Int, RouteOfAdministration) -> Unit = { _, _ -> },
    val onDurationChange: (Int, String) -> Unit = { _, _ -> },
    val onInstructionsChange: (Int, String) -> Unit = { _, _ -> },
)

/** All the allergies on the patient's record. [outdated] when they couldn't be read again since the page opened. */
internal data class RecordedAllergies(val allergies: List<Allergy>, val outdated: Boolean = false)

/**
 * The evolucion's formulary prescriptions. Each becomes one of the patient's treatments when the
 * evolucion is signed, so a drug comes from the formulary (searched inline, like discharge's
 * diagnosis picker) and dose and frequency are required.
 *
 * [allergies] has, per row, those its drug matches by name. As that misses most of what an allergy rules out,
 * all the [recorded] ones are always shown too.
 */
@Composable
internal fun PrescriptionRows(
    rows: List<RxRow>,
    allergies: List<List<Allergy>>,
    recorded: RecordedAllergies,
    search: DrugSearch?,
    callbacks: PrescriptionCallbacks,
    errors: FormErrors<EvoField> = FormErrors(),
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        RecordedAllergiesPanel(recorded)
        rows.forEachIndexed { index, row ->
            PrescriptionCard(
                index = index,
                row = row,
                allergies = allergies.getOrNull(index).orEmpty(),
                // Right above the first row the panel is enough, unless it is so long that its top is out of sight.
                reminder = recorded.allergies.takeIf { index > 0 || it.size > 2 },
                search = search?.takeIf { it.row == index },
                callbacks = callbacks,
                errors = errors,
            )
        }
        GhostSmallButton("+ Agregar medicamento", onClick = callbacks.onAdd, testTag = "evo_new_rx_add_button")
    }
}

@Composable
private fun PrescriptionCard(
    index: Int,
    row: RxRow,
    allergies: List<Allergy>,
    reminder: List<Allergy>?,
    search: DrugSearch?,
    callbacks: PrescriptionCallbacks,
    errors: FormErrors<EvoField> = FormErrors(),
) {
    Surface(
        shape = fieldShape,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, if (allergies.isEmpty()) HissFaint else HissWarn),
        modifier = Modifier.fillMaxWidth().testTag("evo_new_rx_row_$index"),
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
                Column(modifier = Modifier.weight(1f)) {
                    val drug = row.drug
                    if (drug == null) {
                        if (reminder != null) AllergyReminder(index, reminder)
                        DrugSearchField(index, row.query, search, callbacks, errors)
                    } else {
                        SelectedDrug(index, drug, onClear = { callbacks.onDrugCleared(index) })
                    }
                }
                RemoveRowButton(onClick = { callbacks.onRemove(index) }, testTag = "evo_new_rx_remove_$index")
            }
            if (allergies.isNotEmpty()) AllergyWarning(index, allergies)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val doseField = EvoField(EvoFieldKind.RX_DOSE, index)
                RxTextField(
                    row.dose,
                    "Dosis *",
                    "Ej: 50 mg",
                    Modifier.weight(1f).revealWhenInvalid(errors, doseField),
                    "evo_new_rx_dose_$index",
                    error = errors[doseField],
                ) {
                    callbacks.onDoseChange(index, it)
                }
                val frequencyField = EvoField(EvoFieldKind.RX_FREQUENCY, index)
                RxTextField(
                    row.frequency,
                    "Frecuencia *",
                    "Ej: Cada 24 h",
                    Modifier.weight(1f).revealWhenInvalid(errors, frequencyField),
                    "evo_new_rx_frequency_$index",
                    error = errors[frequencyField],
                ) {
                    callbacks.onFrequencyChange(index, it)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SelectField(
                    label = { Text("Via", fontSize = 12.sp) },
                    options = RouteOfAdministration.entries.map { it.toDisplayLabel() },
                    selected = row.route?.toDisplayLabel().orEmpty(),
                    onSelect = { label ->
                        RouteOfAdministration.entries.find { it.toDisplayLabel() == label }?.let { callbacks.onRouteChange(index, it) }
                    },
                    modifier = Modifier.weight(1f),
                    testTag = "evo_new_rx_route_$index",
                )
                RxTextField(row.duration, "Duracion", "Ej: 30 dias", Modifier.weight(1f), "evo_new_rx_duration_$index") {
                    callbacks.onDurationChange(index, it)
                }
            }
            RxTextField(row.instructions, "Indicaciones", "Ej: Con el desayuno", Modifier.fillMaxWidth(), "evo_new_rx_instructions_$index") {
                callbacks.onInstructionsChange(index, it)
            }
        }
    }
}

@Composable
private fun DrugSearchField(index: Int, query: String, search: DrugSearch?, callbacks: PrescriptionCallbacks, errors: FormErrors<EvoField>) {
    val field = EvoField(EvoFieldKind.RX_DRUG, index)
    FormTextField(
        value = query,
        onValueChange = { callbacks.onQueryChange(index, it) },
        label = { Text("Medicamento *", fontSize = 12.sp) },
        placeholder = "Buscar en el formulario",
        error = errors[field],
        modifier = Modifier.fillMaxWidth().revealWhenInvalid(errors, field).testTag("evo_new_rx_drug_field_$index"),
    )
    val answer = search?.takeIf { it.query == query.trim() }
    val results = answer?.results
    when {
        answer?.error != null -> LoadErrorMessage(answer.error, callbacks.onRetrySearch, Modifier.padding(top = 4.dp))
        !results.isNullOrEmpty() -> Surface(
            shape = fieldShape,
            border = BorderStroke(1.dp, HissFaint),
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
        ) {
            Column {
                results.forEachIndexed { option, drug ->
                    if (option > 0) HorizontalDivider(color = HissFaint)
                    Column(
                        modifier = Modifier.fillMaxWidth().clickable(enabled = !fieldsLocked) { callbacks.onDrugSelected(index, drug) }
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                            .testTag("evo_new_rx_drug_option_${index}_$option"),
                    ) {
                        Text(drug.displayName, fontSize = FieldFontSize, fontWeight = FontWeight.Medium)
                        drug.therapeuticGroup?.let { Text(it, fontSize = 11.sp, color = HissInk2) }
                    }
                }
            }
        }
        results != null && query.trim().length >= MIN_DRUG_QUERY_LENGTH -> Text(
            "Sin resultados en el formulario",
            fontFamily = FontFamily.Monospace,
            fontSize = 10.sp,
            color = HissInk2,
            modifier = Modifier.padding(top = 4.dp),
        )
    }
}

@Composable
private fun SelectedDrug(index: Int, drug: Drug, onClear: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.testTag("evo_new_rx_drug_selected_$index")) {
        Column(modifier = Modifier.weight(1f)) {
            Text(drug.displayName, fontSize = FieldFontSize, fontWeight = FontWeight.SemiBold)
            drug.therapeuticGroup?.let { Text(it, fontSize = 11.sp, color = HissInk2) }
        }
        TextButton(onClick = onClear, enabled = !fieldsLocked, modifier = Modifier.testTag("evo_new_rx_drug_clear_$index")) {
            Text("Cambiar", fontSize = FieldFontSize)
        }
    }
}

/** What the prescriber has to check for themselves; the warning on a matching drug is what stands out. */
@Composable
private fun RecordedAllergiesPanel(recorded: RecordedAllergies) {
    Surface(
        shape = fieldShape,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, HissFaint),
        modifier = Modifier.fillMaxWidth().testTag("evo_new_rx_allergies"),
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            FieldLabel("Alergias registradas del paciente")
            if (recorded.allergies.isEmpty()) {
                Text("Ninguna registrada. Eso no confirma que el paciente no tenga alergias.", fontSize = FieldFontSize)
            } else {
                AllergyList(recorded.allergies.bySeverity())
            }
            if (recorded.outdated) {
                Text(
                    "No se pudieron volver a leer las alergias: puede faltar alguna reciente.",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            Text(
                "La app solo compara nombres: no detecta otros medicamentos relacionados con una alergia. " +
                    "Debe revisarlo quien prescribe.",
                fontSize = 12.sp,
                color = HissInk2,
            )
        }
    }
}

/** [RecordedAllergiesPanel] in a line, over the search of a drug that is far below it. */
@Composable
private fun AllergyReminder(index: Int, recorded: List<Allergy>) {
    val names = recorded.bySeverity().joinToString(", ") { allergy ->
        allergy.description + allergy.severity?.let { " (${it.toDisplayLabel()})" }.orEmpty()
    }
    Text(
        if (names.isEmpty()) "Alergias: ninguna registrada" else "Alergias: $names",
        fontSize = 12.sp,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.padding(bottom = 4.dp).testTag("evo_new_rx_allergy_reminder_$index"),
    )
}

/** A warning, not a block: the prescriber may know the allergy doesn't apply, but must see it. */
@Composable
private fun AllergyWarning(index: Int, allergies: List<Allergy>) {
    Surface(
        shape = fieldShape,
        color = HissWarnWash,
        modifier = Modifier.fillMaxWidth().testTag("evo_new_rx_allergy_$index"),
    ) {
        Text(
            "Alergia registrada: " + allergies.joinToString(", ") { it.description },
            color = HissWarn,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
        )
    }
}

@Composable
private fun RxTextField(
    value: String,
    label: String,
    placeholder: String,
    modifier: Modifier,
    testTag: String,
    error: String? = null,
    onValueChange: (String) -> Unit,
) {
    FormTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label, fontSize = 12.sp) },
        placeholder = placeholder,
        error = error,
        modifier = modifier.testTag(testTag),
    )
}
