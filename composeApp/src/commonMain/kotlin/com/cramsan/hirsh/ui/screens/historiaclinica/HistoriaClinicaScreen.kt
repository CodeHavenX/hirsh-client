package com.cramsan.hirsh.ui.screens.historiaclinica

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.cramsan.hirsh.model.HcSectionKey
import com.cramsan.hirsh.model.HistoriaClinica
import com.cramsan.hirsh.model.MotivoIngreso
import com.cramsan.hirsh.model.bedNumber
import com.cramsan.hirsh.model.isReadyToSign
import com.cramsan.hirsh.model.serviceName
import com.cramsan.hirsh.ui.components.Chip
import com.cramsan.hirsh.ui.components.EncounterTopBar
import com.cramsan.hirsh.ui.components.FieldFontSize
import com.cramsan.hirsh.ui.components.FieldLabel
import com.cramsan.hirsh.ui.components.FormSectionCaption
import com.cramsan.hirsh.ui.components.FormTextArea
import com.cramsan.hirsh.ui.components.FormTextField
import com.cramsan.hirsh.ui.components.HcStatusBadge
import com.cramsan.hirsh.ui.components.LoadErrorMessage
import com.cramsan.hirsh.ui.components.LockedFields
import com.cramsan.hirsh.ui.components.NARROW_LAYOUT_WIDTH
import com.cramsan.hirsh.ui.components.NoteStatusBadge
import com.cramsan.hirsh.ui.components.PdfDownloadButton
import com.cramsan.hirsh.ui.components.PdfDownloadStatus
import com.cramsan.hirsh.ui.components.PrimaryButton
import com.cramsan.hirsh.ui.components.ScreenMessage
import com.cramsan.hirsh.ui.components.SecondaryButton
import com.cramsan.hirsh.ui.components.SelectField
import com.cramsan.hirsh.ui.components.SigningNeedsLicenseNotice
import com.cramsan.hirsh.ui.components.fieldShape
import com.cramsan.hirsh.ui.components.fieldsLocked
import com.cramsan.hirsh.ui.components.instantDialogProperties
import com.cramsan.hirsh.ui.forms.GuardUnsavedChanges
import com.cramsan.hirsh.ui.forms.LeaveGuard
import com.cramsan.hirsh.ui.forms.leaveGuard
import com.cramsan.hirsh.ui.forms.revealWhenInvalid
import com.cramsan.hirsh.ui.theme.HissAccent
import com.cramsan.hirsh.ui.theme.HissAccentWash
import com.cramsan.hirsh.ui.theme.HissFaint
import com.cramsan.hirsh.ui.theme.HissInk
import com.cramsan.hirsh.ui.theme.HissInk2
import com.cramsan.hirsh.ui.theme.HissRadiusDefault
import com.cramsan.hirsh.ui.theme.HissSuccess
import com.cramsan.hirsh.ui.theme.HissWarn
import com.cramsan.hirsh.ui.theme.HissWarnWash
import hirsh_client.composeapp.generated.resources.Res
import hirsh_client.composeapp.generated.resources.check
import hirsh_client.composeapp.generated.resources.radio_button_unchecked
import org.jetbrains.compose.resources.painterResource
import org.koin.compose.viewmodel.koinViewModel

/** Two reasons for admission fit side by side from here, checkboxes and all: a tablet has room beside the sections. */
private val TWO_MOTIVOS_WIDTH = 400.dp

private const val OTROS_DETALLE_LABEL = "Detalle si \"Otros\""

@Composable
fun HistoriaClinicaScreen(
    patientId: String,
    hospId: String,
    onClose: () -> Unit,
    leaveGuard: LeaveGuard = leaveGuard(),
    viewModel: HistoriaClinicaViewModel = koinViewModel(),
) {
    val uiState by viewModel.uiState.collectAsState()

    LaunchedEffect(patientId, hospId) {
        viewModel.load(patientId, hospId)
    }

    GuardUnsavedChanges(leaveGuard, uiState.hasUnsavedChanges, onBack = onClose)

    HistoriaClinicaScreenContent(
        uiState = uiState,
        onClose = { leaveGuard.leave(onClose) },
        onOpenPrintPreview = viewModel::openPrintPreview,
        onDownloadPdf = viewModel::downloadPdf,
        onClosePrintPreview = viewModel::closePrintPreview,
        // Opening another section drops what isn't saved in this one, as closing the page does.
        onSelectSection = { section ->
            if (section != uiState.activeSection) leaveGuard.leave { viewModel.selectSection(section) }
        },
        onMotivoOptionChange = viewModel::onMotivoOptionChange,
        onMotivoOtrosDetalleChange = viewModel::onMotivoOtrosDetalleChange,
        onFieldChange = viewModel::onFieldChange,
        onKeepMine = viewModel::keepMine,
        onTakeTheirs = viewModel::takeTheirs,
        onSave = viewModel::save,
        onSign = viewModel::sign,
        onRetry = viewModel::retry,
    )
}

/** All rendering lives here, taking [uiState] as plain data, so `*Previews.kt` never needs a real ViewModel. */
@Composable
internal fun HistoriaClinicaScreenContent(
    uiState: HistoriaClinicaUiState,
    onClose: () -> Unit,
    onOpenPrintPreview: () -> Unit,
    onClosePrintPreview: () -> Unit,
    onSelectSection: (HcSectionKey) -> Unit,
    onMotivoOptionChange: (String, Boolean) -> Unit,
    onMotivoOtrosDetalleChange: (String) -> Unit,
    onFieldChange: (String, String) -> Unit,
    onSave: () -> Unit,
    onSign: () -> Unit,
    onRetry: () -> Unit,
    onDownloadPdf: () -> Unit = {},
    onKeepMine: (String) -> Unit = {},
    onTakeTheirs: (String) -> Unit = {},
) {
    val patient = uiState.patient
    val hospitalizacion = uiState.hospitalizacion

    Column(modifier = Modifier.fillMaxSize()) {
        when {
            uiState.isLoading -> ScreenMessage("Cargando...", modifier = Modifier.padding(24.dp))
            uiState.loadError != null -> LoadErrorMessage(uiState.loadError, onRetry = onRetry, modifier = Modifier.padding(24.dp))
            patient == null -> ScreenMessage("Paciente no encontrado", modifier = Modifier.padding(24.dp))
            hospitalizacion == null -> ScreenMessage("Hospitalizacion no encontrada", modifier = Modifier.padding(24.dp))
            else -> {
                val historiaClinica = uiState.historiaClinica
                EncounterTopBar(
                    title = "Historia Clinica · ${patient.fullName} ${patient.medicalRecordNumber}",
                    onClose = onClose,
                    meta = {
                        Chip(hospitalizacion.serviceName)
                        Chip("Cama ${hospitalizacion.bedNumber}")
                        HcStatusBadge(historiaClinica)
                        historiaClinica.status?.let { NoteStatusBadge(it, historiaClinica.draftDeadline) }
                    },
                    actions = {
                        if (uiState.canSign) {
                            PrimaryButton(
                                text = "Firmar",
                                onClick = onSign,
                                enabled = !uiState.isSigning && !uiState.mustSaveBeforeSigning && historiaClinica.isReadyToSign(),
                                modifier = Modifier.testTag("hc_sign_button"),
                            )
                        }
                        if (uiState.canDownloadPdf) {
                            PdfDownloadButton(uiState.pdfDownload, onClick = onDownloadPdf)
                        }
                        PrimaryButton(
                            text = "Imprimir",
                            onClick = onOpenPrintPreview,
                            modifier = Modifier.testTag("hc_print_button"),
                        )
                    },
                )
                PdfDownloadStatus(uiState.pdfDownload, modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp))
                if (uiState.needsLicenseToSign) {
                    SigningNeedsLicenseNotice(modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp))
                }
                if (uiState.mustSaveBeforeSigning) {
                    Text(
                        SIGN_UNSAVED_ERROR,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp).testTag("hc_sign_unsaved"),
                    )
                }
                if (uiState.showPrintPreview) {
                    Dialog(
                        onDismissRequest = onClosePrintPreview,
                        properties = instantDialogProperties(usePlatformDefaultWidth = false),
                    ) {
                        HistoriaClinicaPrintable(
                            patient = patient,
                            hospitalizacion = hospitalizacion,
                            historiaClinica = historiaClinica,
                            onBack = onClosePrintPreview,
                        )
                    }
                }
                val section = @Composable {
                    // Once signed nothing more can be saved, so what is typed meanwhile would be lost.
                    LockedFields(uiState.isSigning) {
                        OpenSection(uiState, onMotivoOptionChange, onMotivoOtrosDetalleChange, onFieldChange, onKeepMine, onTakeTheirs, onSave)
                    }
                }
                val scrollState = rememberScrollState()
                // Also once the page says it was signed meanwhile, which is at the top.
                LaunchedEffect(uiState.activeSection, uiState.closedMeanwhile) { scrollState.scrollTo(0) }
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    if (maxWidth < NARROW_LAYOUT_WIDTH) {
                        Column(
                            modifier = Modifier.fillMaxSize().verticalScroll(scrollState).padding(24.dp).testTag("screen_scroll_container"),
                            verticalArrangement = Arrangement.spacedBy(24.dp),
                        ) {
                            ClosedMeanwhileNotice(uiState)
                            HcSectionPicker(historiaClinica, uiState.activeSection, onSelectSection)
                            Column { section() }
                        }
                    } else {
                        Row(modifier = Modifier.fillMaxSize().padding(24.dp), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                            HcSectionNav(historiaClinica, uiState.activeSection, onSelectSection)
                            Column(modifier = Modifier.weight(1f).verticalScroll(scrollState).testTag("screen_scroll_container")) {
                                ClosedMeanwhileNotice(uiState, modifier = Modifier.padding(bottom = 24.dp))
                                section()
                            }
                        }
                    }
                }
            }
        }
    }
}

/** The fields of the section that is open, and the button that saves them. */
@Composable
private fun OpenSection(
    uiState: HistoriaClinicaUiState,
    onMotivoOptionChange: (String, Boolean) -> Unit,
    onMotivoOtrosDetalleChange: (String) -> Unit,
    onFieldChange: (String, String) -> Unit,
    onKeepMine: (String) -> Unit,
    onTakeTheirs: (String) -> Unit,
    onSave: () -> Unit,
) {
    val withConflict = @Composable { key: String, field: @Composable () -> Unit ->
        FieldWithConflict(uiState, key, onKeepMine, onTakeTheirs, field)
    }
    FormSectionCaption(sectionLabel(uiState.activeSection))
    Column(modifier = Modifier.padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        if (uiState.activeSection == HcSectionKey.MOTIVO_INGRESO) {
            MotivoIngresoForm(
                draft = uiState.motivoIngresoDraft,
                enabled = !uiState.isReadOnly,
                onOptionChange = onMotivoOptionChange,
                onOtrosDetalleChange = onMotivoOtrosDetalleChange,
                withConflict = withConflict,
            )
        } else {
            SectionForm(
                specs = HC_SECTION_FIELDS[uiState.activeSection].orEmpty(),
                values = uiState.fieldValues,
                enabled = !uiState.isReadOnly,
                onFieldChange = onFieldChange,
                withConflict = withConflict,
            )
        }
    }
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        uiState.error?.let {
            Text(
                it,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f).testTag("hc_error"),
            )
        }
        if (!uiState.isReadOnly) {
            PrimaryButton(
                text = "Guardar seccion",
                onClick = onSave,
                enabled = !uiState.isSaving && !uiState.isSigning,
                modifier = Modifier.testTag("hc_save_section_button"),
            )
        }
    }
}

/** [field], followed by what another user wrote in it meanwhile if the open section has a conflict there. */
@Composable
private fun FieldWithConflict(
    uiState: HistoriaClinicaUiState,
    key: String,
    onKeepMine: (String) -> Unit,
    onTakeTheirs: (String) -> Unit,
    field: @Composable () -> Unit,
) {
    Column(
        modifier = Modifier.revealWhenInvalid(uiState.conflictErrors, key),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        field()
        uiState.conflicts[key]?.let { theirs ->
            ConflictNotice(
                theirs = theirs,
                testTag = "hc_conflict_$key",
                onKeepMine = { onKeepMine(key) },
                onTakeTheirs = { onTakeTheirs(key) },
            )
        }
    }
}

/** What another user wrote in the field above, which the user can also copy from to combine both. */
@Composable
private fun ConflictNotice(theirs: String, testTag: String, onKeepMine: () -> Unit, onTakeTheirs: () -> Unit) {
    WarningPanel(Modifier.testTag(testTag)) {
        if (theirs.isBlank()) {
            Text("Otro usuario dejo este campo vacio", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = HissWarn)
        } else {
            Text("Otro usuario escribio en este campo:", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = HissWarn)
            SelectionContainer { Text(theirs, fontSize = FieldFontSize, color = HissInk) }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            SecondaryButton("Conservar lo mio", onKeepMine, Modifier.testTag("${testTag}_mine"), color = HissInk)
            SecondaryButton("Usar lo del otro", onTakeTheirs, Modifier.testTag("${testTag}_theirs"), color = HissInk)
        }
    }
}

/** That the page can't be saved any more, and what the user had typed in it, apart from what was signed so they can copy it. */
@Composable
private fun ClosedMeanwhileNotice(uiState: HistoriaClinicaUiState, modifier: Modifier = Modifier) {
    val reason = uiState.closedMeanwhile ?: return
    WarningPanel(modifier.testTag("hc_unsaved_text")) {
        Text(reason, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = HissWarn)
        if (uiState.unsavedText.isNotEmpty()) {
            Text(
                "Lo que habias escrito en ${sectionLabel(uiState.activeSection)} no se guardo. Copialo antes de salir si lo necesitas:",
                fontSize = 12.sp,
                color = HissInk,
            )
            SelectionContainer {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    uiState.unsavedText.forEach { (key, value) ->
                        Column {
                            Text(fieldLabel(uiState.activeSection, key), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = HissInk)
                            Text(unsavedValue(key, value), fontSize = FieldFontSize, color = HissInk)
                        }
                    }
                }
            }
        }
    }
}

private fun fieldLabel(section: HcSectionKey, key: String): String =
    HC_SECTION_FIELDS[section]?.find { it.key == key }?.label
        ?: MOTIVO_INGRESO_OPTIONS.find { it.key == key }?.label
        ?: OTROS_DETALLE_LABEL

private fun unsavedValue(key: String, value: String): String = when {
    MOTIVO_INGRESO_OPTIONS.any { it.key == key } -> if (value.toBoolean()) "Marcado" else "Sin marcar"
    value.isBlank() -> "Lo dejaste vacio"
    else -> value
}

/** The wash is light in both themes, so its text stays ink. */
@Composable
private fun WarningPanel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Surface(shape = fieldShape, color = HissWarnWash, border = BorderStroke(1.dp, HissWarn), modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            content = content,
        )
    }
}

private fun sectionLabel(key: HcSectionKey): String = key.label

@Composable
private fun HcSectionNav(
    historiaClinica: HistoriaClinica,
    activeSection: HcSectionKey,
    onSelectSection: (HcSectionKey) -> Unit,
) {
    Column(
        modifier = Modifier.width(220.dp).dashedEndBorder(HissFaint).padding(end = 24.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        HcSectionKey.entries.forEach { key ->
            if (!key.implemented) {
                HcNavStub(key.label)
            } else {
                HcNavItem(
                    label = key.label,
                    active = key == activeSection,
                    complete = historiaClinica.isSectionComplete(key),
                    onClick = { onSelectSection(key) },
                    testTag = "hc_nav_${key.name}",
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

/** [HcSectionNav] for a phone, above the section instead of beside it. The sections still to come are left out. */
@Composable
private fun HcSectionPicker(
    historiaClinica: HistoriaClinica,
    activeSection: HcSectionKey,
    onSelectSection: (HcSectionKey) -> Unit,
) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        HcSectionKey.entries.filter { it.implemented }.forEach { key ->
            HcNavItem(
                label = key.label,
                active = key == activeSection,
                complete = historiaClinica.isSectionComplete(key),
                onClick = { onSelectSection(key) },
                testTag = "hc_nav_${key.name}",
            )
        }
    }
}

@Composable
private fun HcNavItem(
    label: String,
    active: Boolean,
    complete: Boolean,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier,
) {
    val containerColor = if (active) HissAccentWash else Color.Transparent
    val borderColor = if (active) HissAccent else Color.Transparent
    val textColor = if (active) HissAccent else HissInk2
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(HissRadiusDefault),
        color = containerColor,
        border = BorderStroke(1.5.dp, borderColor),
        modifier = modifier.testTag(testTag),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painterResource(if (complete) Res.drawable.check else Res.drawable.radio_button_unchecked),
                contentDescription = null,
                // .hc-nav-item.active .hc-nav-ico (3 classes) outranks .hc-nav-ico-done (1 class) in the
                // mock's CSS cascade -- an active AND complete item shows the accent-colored icon, not
                // the success-green one; success only wins when complete but not active.
                tint = if (!active && complete) HissSuccess else textColor,
                modifier = Modifier.width(16.dp).height(12.dp),
            )
            Text(label, fontSize = 13.sp, fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium, color = textColor)
        }
    }
}

@Composable
private fun HcNavStub(label: String) {
    Row(
        modifier = Modifier.fillMaxWidth().alpha(0.55f).padding(horizontal = 10.dp, vertical = 9.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("…", fontSize = 11.sp, color = HissInk2, modifier = Modifier.width(16.dp))
        Text(label, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = HissInk2, modifier = Modifier.weight(1f))
        Text(
            "PROXIMAMENTE",
            fontFamily = FontFamily.Monospace,
            fontSize = 8.sp,
            letterSpacing = 0.32.sp,
            color = HissInk2,
            modifier = Modifier
                .border(BorderStroke(1.dp, HissFaint), RoundedCornerShape(4.dp))
                .padding(horizontal = 5.dp, vertical = 1.dp),
        )
    }
}

@Composable
private fun SectionForm(
    specs: List<HcFieldSpec>,
    values: Map<String, String>,
    enabled: Boolean,
    onFieldChange: (String, String) -> Unit,
    withConflict: @Composable (key: String, field: @Composable () -> Unit) -> Unit,
) {
    specs.forEach { spec -> withConflict(spec.key) { SectionField(spec, values[spec.key].orEmpty(), enabled, onFieldChange) } }
}

@Composable
private fun SectionField(spec: HcFieldSpec, value: String, enabled: Boolean, onFieldChange: (String, String) -> Unit) {
    when (spec.type) {
        HcFieldType.SELECT -> SelectField(
            label = { FieldLabel(spec.label) },
            options = spec.options,
            selected = value,
            onSelect = { onFieldChange(spec.key, it) },
            testTag = "hc_field_${spec.key}",
            enabled = enabled,
        )
        HcFieldType.TEXTAREA -> FormTextArea(
            value = value,
            onValueChange = { onFieldChange(spec.key, it) },
            label = { FieldLabel(spec.label) },
            minLines = spec.rows,
            readOnly = !enabled,
            modifier = Modifier.fillMaxWidth().testTag("hc_field_${spec.key}"),
        )
        HcFieldType.TEXT -> FormTextField(
            value = value,
            onValueChange = { onFieldChange(spec.key, it) },
            label = { FieldLabel(spec.label) },
            readOnly = !enabled,
            modifier = Modifier.fillMaxWidth().testTag("hc_field_${spec.key}"),
        )
    }
}

@Composable
private fun MotivoIngresoForm(
    draft: MotivoIngreso,
    enabled: Boolean,
    onOptionChange: (String, Boolean) -> Unit,
    onOtrosDetalleChange: (String) -> Unit,
    withConflict: @Composable (key: String, field: @Composable () -> Unit) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            FieldLabel("Motivos de ingreso (marcar los que correspondan)")
            FlowOfMotivoOptions(draft = draft, enabled = enabled, onOptionChange = onOptionChange)
        }
        withConflict(OTROS_DETALLE) {
            FormTextField(
                value = draft.otrosDetalle,
                onValueChange = onOtrosDetalleChange,
                label = { FieldLabel(OTROS_DETALLE_LABEL) },
                readOnly = !enabled,
                modifier = Modifier.fillMaxWidth().testTag("hc_motivo_otros_detalle_field"),
            )
        }
    }
}

@Composable
private fun FlowOfMotivoOptions(
    draft: MotivoIngreso,
    enabled: Boolean,
    onOptionChange: (String, Boolean) -> Unit,
) {
    BoxWithConstraints {
        val perRow = if (maxWidth < TWO_MOTIVOS_WIDTH) 1 else 2
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            MOTIVO_INGRESO_OPTIONS.chunked(perRow).forEach { rowOptions ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    rowOptions.forEach { option ->
                        MotivoOptionChip(
                            option = option,
                            checked = draft.isChecked(option.key),
                            enabled = enabled && !fieldsLocked,
                            onCheckedChange = { checked -> onOptionChange(option.key, checked) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    repeat(perRow - rowOptions.size) { Spacer(modifier = Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun MotivoOptionChip(
    option: MotivoIngresoOption,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = { onCheckedChange(!checked) },
        enabled = enabled,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.5.dp, HissFaint),
        modifier = modifier.testTag("hc_motivo_option_${option.key}"),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Checkbox(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled)
            Text(option.label, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface)
        }
    }
}

private fun Modifier.dashedEndBorder(color: Color): Modifier = drawBehind {
    drawLine(
        color = color,
        start = Offset(size.width, 0f),
        end = Offset(size.width, size.height),
        strokeWidth = 1.dp.toPx(),
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 3.dp.toPx())),
    )
}
