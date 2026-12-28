package com.cramsan.hirsh.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.cramsan.hirsh.model.Allergy
import com.cramsan.hirsh.model.AllergyType
import com.cramsan.hirsh.model.NoteStatus
import com.cramsan.hirsh.model.Severity
import com.cramsan.hirsh.ui.preview.PreviewComponent
import com.cramsan.hirsh.ui.preview.PreviewResponsive
import com.cramsan.hirsh.ui.theme.HirshTheme
import com.cramsan.hirsh.ui.theme.HissWarn

private data class SamplePatientRow(
    val id: String,
    val name: String,
    val doctor: String,
)

private val sampleRows = listOf(
    SamplePatientRow("HCL-2201", "Karla Ricaldi", "Dr. A. Patel"),
    SamplePatientRow("HCL-2202", "Jesus Mendoza", "Dr. R. Salas"),
)

@PreviewComponent
@Composable
private fun DataTablePreview() {
    HirshTheme {
        DataTable(
            columns = listOf(
                DataTableColumn<SamplePatientRow>(label = "HCL", weight = 0.6f) { Text(it.id) },
                DataTableColumn<SamplePatientRow>(label = "Nombre", weight = 2f) { Text(it.name) },
                DataTableColumn<SamplePatientRow>(label = "Medico", weight = 1f) { Text(it.doctor) },
            ),
            rows = sampleRows,
            onRowClick = {},
            isHighlighted = { it == sampleRows.first() },
        )
    }
}

@PreviewComponent
@Composable
private fun StatusBadgePreview() {
    HirshTheme {
        Column {
            StatusBadge("Activa", BadgeTone.Progress)
            Spacer(Modifier.height(4.dp))
            StatusBadge("Alta", BadgeTone.Done)
            Spacer(Modifier.height(4.dp))
            StatusBadge("Alergia", BadgeTone.Warn)
            Spacer(Modifier.height(4.dp))
            StatusBadge("Inactivo", BadgeTone.Off)
        }
    }
}

@PreviewComponent
@Composable
private fun NoteStatusBadgePreview() {
    HirshTheme {
        Column {
            NoteStatus.entries.forEach { status ->
                NoteStatusBadge(status)
                Spacer(Modifier.height(4.dp))
            }
        }
    }
}

@PreviewComponent
@Composable
private fun SigningNeedsLicenseNoticePreview() {
    HirshTheme {
        SigningNeedsLicenseNotice()
    }
}

@PreviewComponent
@Composable
private fun ChipPreview() {
    HirshTheme {
        Chip("20 May 2026")
    }
}

@PreviewComponent
@Composable
private fun KeyValueRowPreview() {
    HirshTheme {
        KeyValueRow("DNI", "45123890")
    }
}

@PreviewComponent
@Composable
private fun ReadOnlyFieldPreview() {
    HirshTheme {
        ReadOnlyField("Subjetivo", "Paciente refiere mejoria del animo, sin ideacion suicida.")
    }
}

@PreviewComponent
@Composable
private fun VisitCardPreview() {
    HirshTheme {
        VisitCard(
            title = "Psiquiatria",
            meta = "20 May 2026 -> En curso · Dr. A. Patel",
            summary = "Episodio depresivo moderado con sintomas de ansiedad.",
            active = true,
            onClick = {},
            trailing = { StatusBadge("Activa", BadgeTone.Progress) },
        )
    }
}

@PreviewComponent
@Composable
private fun PrintableSummaryPreview() = SamplePrintableSummary()

@PreviewResponsive
@Composable
private fun PrintableSummaryPagePreview() = SamplePrintableSummary()

@Composable
private fun SamplePrintableSummary() {
    HirshTheme {
        PrintableSummary(
            title = "VISTA PREVIA · HISTORIA CLINICA",
            onBack = {},
            subtitle = "Historia Clinica · Psiquiatria (UHSMA)",
            metaItems = listOf(
                "Paciente" to "Karla Sofia Ricaldi Sedano",
                "DNI" to "70083906",
                "Fecha de ingreso" to "20 May 2026 · 14:30",
                "Medico responsable" to "Dr. Reyes",
                "N° Historia" to "HC-00129",
                "Cama" to "01",
            ),
            sections = listOf(
                PrintableSection("Filiacion") {
                    PrintableKvLines(listOf("Edad" to "13 anos", "DNI" to "70083906"))
                },
                PrintableSection("Enfermedad Actual") {
                    PrintableSectionText("Episodio actual de heteroagresividad hacia los padres.")
                },
            ),
            signatureName = "Dr. Reyes",
        )
    }
}

@PreviewResponsive
@Composable
private fun AppScaffoldPreview() {
    HirshTheme {
        AppScaffold(
            items = listOf(
                NavItem(label = "Pacientes", destination = "patients"),
                NavItem(label = "Cuentas", destination = "accounts"),
            ),
            selectedDestination = "patients",
            onNavigate = {},
        ) {
            Box(modifier = Modifier.fillMaxSize().padding(24.dp)) {
                Text("Contenido", style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@PreviewComponent
@Composable
private fun EncounterTopBarPreview() {
    HirshTheme {
        EncounterTopBar(
            title = "Evolucion",
            onClose = {},
            meta = {
                Chip("20 May 2026")
                Chip("Psiquiatria")
            },
            actions = {
                StatusBadge("En progreso", BadgeTone.Progress)
            },
        )
    }
}

private val sampleAllergies = listOf(
    Allergy("a1", AllergyType.MEDICATION, "Penicilina", Severity.SEVERE, "Urticaria generalizada tras la primera dosis, 2019."),
    Allergy("a2", AllergyType.FOOD, "Mariscos", severity = null),
)

@PreviewComponent
@Composable
private fun AllergyListPreview() {
    HirshTheme {
        Column {
            AllergyList(allergies = sampleAllergies)
            Spacer(Modifier.height(12.dp))
            AllergyList(allergies = sampleAllergies, onEdit = {}, onRequestDelete = {}, confirmingDeleteId = "a2", onConfirmDelete = {}, onCancelDelete = {})
            Spacer(Modifier.height(12.dp))
            AllergyList(allergies = emptyList())
        }
    }
}

@PreviewComponent
@Composable
private fun LoadErrorMessagePreview() {
    HirshTheme {
        Column {
            LoadErrorMessage(LoadError.UNREACHABLE, onRetry = {})
            Spacer(Modifier.height(16.dp))
            LoadErrorMessage(LoadError.FORBIDDEN, onRetry = {})
        }
    }
}

@PreviewComponent
@Composable
private fun FormTextFieldPreview() {
    HirshTheme {
        Column {
            FormTextField(value = "Karla Sofia", onValueChange = {}, label = { RequiredFieldLabel("Nombres") })
            Spacer(Modifier.height(12.dp))
            FormTextArea(value = "", onValueChange = {}, minLines = 3, label = { FieldLabel("Observaciones") })
        }
    }
}

@PreviewComponent
@Composable
private fun ButtonsPreview() {
    HirshTheme {
        Column {
            PrimaryButton("Guardar cambios", onClick = {})
            Spacer(Modifier.height(4.dp))
            PrimaryButton("Guardar cambios", onClick = {}, enabled = false)
            Spacer(Modifier.height(4.dp))
            SecondaryButton("Cancelar", onClick = {})
            Spacer(Modifier.height(4.dp))
            SecondaryButton("Descartar", onClick = {}, color = HissWarn)
        }
    }
}

@PreviewComponent
@Composable
private fun ScreenHeaderPreview() {
    HirshTheme {
        ScreenHeader(breadcrumb = "PACIENTES ›", title = "Registrar nuevo paciente")
    }
}

@PreviewComponent
@Composable
private fun HissCardPreview() {
    HirshTheme {
        HissCard {
            InitialsAvatar("Karla Ricaldi", modifier = Modifier.padding(18.dp))
        }
    }
}

@PreviewComponent
@Composable
private fun EmptyBoxPreview() {
    HirshTheme {
        EmptyBox("Sin evoluciones registradas.")
    }
}

@PreviewComponent
@Composable
private fun EvoTabPreview() {
    HirshTheme {
        Column {
            EvoTab("Evolucion", active = true, testTag = "tab_a") {}
            EvoTab("Examenes", active = false, badgeCount = 2, testTag = "tab_b") {}
        }
    }
}

@PreviewComponent
@Composable
private fun ConnectionFailedMessagePreview() {
    HirshTheme {
        ConnectionFailedMessage(server = "https://hiss.hospital.local", onRetry = {}, onChangeServer = {})
    }
}
