package com.cramsan.hirsh.ui.screens.servicebeds

import androidx.compose.runtime.Composable
import com.cramsan.hirsh.model.Bed
import com.cramsan.hirsh.model.BedOccupant
import com.cramsan.hirsh.model.BedStatus
import com.cramsan.hirsh.model.ClinicalService
import com.cramsan.hirsh.model.ServiceDetails
import com.cramsan.hirsh.model.ServiceType
import com.cramsan.hirsh.ui.preview.PreviewResponsive
import com.cramsan.hirsh.ui.theme.HirshTheme
import kotlin.time.Instant

private val previewService = ClinicalService(
    id = "s1",
    code = "UHSMA",
    details = ServiceDetails("Psiquiatria (UHSMA)", ServiceType.INPATIENT, "Pabellon 2, segundo piso", 8),
    active = true,
)

private val previewBeds = listOf(
    Bed("b1", "01", BedStatus.OCCUPIED, BedOccupant("Maria Gonzalez Huerta", Instant.parse("2026-05-28T15:00:00Z"))),
    Bed("b2", "02", BedStatus.AVAILABLE),
    Bed("b3", "03", BedStatus.RESERVED),
    Bed("b4", "04", BedStatus.MAINTENANCE),
)

@Composable
private fun Content(uiState: ServiceBedsUiState) {
    HirshTheme {
        ServiceBedsScreenContent(uiState = uiState, onBack = {}, onRetry = {}, onAdd = {}, onSetStatus = { _, _ -> })
    }
}

@PreviewResponsive
@Composable
private fun ServiceBedsScreenPreview() =
    Content(ServiceBedsUiState(isLoading = false, service = previewService, beds = previewBeds))

/** A service just created. */
@PreviewResponsive
@Composable
private fun ServiceBedsEmptyPreview() = Content(ServiceBedsUiState(isLoading = false, service = previewService))

@PreviewResponsive
@Composable
private fun AddBedsFormPreview() {
    HirshTheme { AddBedsForm(AddBedsDialog(numbers = "05-16"), onNumbersChange = {}, onConfirm = {}) }
}

@PreviewResponsive
@Composable
private fun AddBedsFormInvalidPreview() {
    HirshTheme {
        AddBedsForm(
            AddBedsDialog(numbers = "03-08", fieldError = "Ya existe en este servicio: 03, 04"),
            onNumbersChange = {},
            onConfirm = {},
        )
    }
}
