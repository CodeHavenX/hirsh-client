package com.cramsan.hirsh.ui.screens.services

import androidx.compose.runtime.Composable
import com.cramsan.hirsh.model.Bed
import com.cramsan.hirsh.model.BedStatus
import com.cramsan.hirsh.model.ClinicalService
import com.cramsan.hirsh.model.ServiceDetails
import com.cramsan.hirsh.model.ServiceType
import com.cramsan.hirsh.ui.components.LoadError
import com.cramsan.hirsh.ui.forms.FormErrors
import com.cramsan.hirsh.ui.forms.REQUIRED_CHOICE
import com.cramsan.hirsh.ui.preview.PreviewResponsive
import com.cramsan.hirsh.ui.theme.HirshTheme

private fun previewBeds(free: Int, occupied: Int) =
    List(free) { Bed("free$it", "$it", BedStatus.AVAILABLE) } + List(occupied) { Bed("taken$it", "1$it", BedStatus.OCCUPIED) }

private val previewServices = listOf(
    ClinicalService("s1", "UHSMA", ServiceDetails("Psiquiatria (UHSMA)", ServiceType.INPATIENT, "Pabellon 2", 8), active = true),
    ClinicalService("s2", "MED-GEN", ServiceDetails("Medicina General", ServiceType.INPATIENT), active = true),
    ClinicalService("s3", "EMERG", ServiceDetails("Emergencia - Topico de Medicina", ServiceType.EMERGENCY), active = true),
    ClinicalService("s4", "PED", ServiceDetails("Pediatria", ServiceType.INPATIENT), active = false),
)

@Composable
private fun Content(uiState: ServicesUiState, onBack: (() -> Unit)? = null) {
    HirshTheme {
        ServicesScreenContent(
            uiState = uiState,
            onRetry = {},
            onAdd = {},
            onOpenBeds = {},
            onEdit = {},
            onDeactivate = {},
            onReactivate = {},
            onBack = onBack,
        )
    }
}

@PreviewResponsive
@Composable
private fun ServicesScreenPreview() = Content(
    ServicesUiState(
        isLoading = false,
        services = previewServices,
        beds = mapOf("s1" to previewBeds(3, 3), "s2" to previewBeds(0, 2), "s3" to emptyList(), "s4" to previewBeds(1, 0)),
    ),
)

/** A hospital that hasn't been set up yet. */
@PreviewResponsive
@Composable
private fun ServicesEmptyPreview() = Content(ServicesUiState(isLoading = false))

/** Opened from an admission that found no services. */
@PreviewResponsive
@Composable
private fun ServicesFromAdmissionPreview() = Content(ServicesUiState(isLoading = false), onBack = {})

@PreviewResponsive
@Composable
private fun ServicesLoadErrorPreview() = Content(ServicesUiState(isLoading = false, loadError = LoadError.UNREACHABLE))

@PreviewResponsive
@Composable
private fun ServiceFormInvalidPreview() {
    HirshTheme {
        ServiceFormFields(
            dialog = ServiceDialog.Edit(
                form = ServiceForm(name = "Psiquiatria Mujeres", code = "UHSMA"),
                fieldErrors = FormErrors(mapOf(ServiceField.CODE to DUPLICATE_CODE_ERROR, ServiceField.TYPE to REQUIRED_CHOICE)),
            ),
            onFormChange = {},
        )
    }
}
