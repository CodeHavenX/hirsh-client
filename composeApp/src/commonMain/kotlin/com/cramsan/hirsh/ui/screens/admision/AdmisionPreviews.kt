package com.cramsan.hirsh.ui.screens.admision

import androidx.compose.runtime.Composable
import com.cramsan.hirsh.model.Allergy
import com.cramsan.hirsh.model.AllergyType
import com.cramsan.hirsh.model.BedRef
import com.cramsan.hirsh.model.DocumentType
import com.cramsan.hirsh.model.Patient
import com.cramsan.hirsh.model.ServiceRef
import com.cramsan.hirsh.model.Sex
import com.cramsan.hirsh.model.UserRef
import com.cramsan.hirsh.ui.forms.FormErrors
import com.cramsan.hirsh.ui.forms.REQUIRED_CHOICE
import com.cramsan.hirsh.ui.preview.PreviewResponsive
import com.cramsan.hirsh.ui.theme.HirshTheme

private val previewPatient = Patient(
    id = "07c98942-3654-4034-b960-f3265814e214",
    medicalRecordNumber = "HC-00142",
    documentType = DocumentType.NID,
    documentNumber = "45678901",
    fullName = "Maria Gonzalez Huerta",
    birthDate = "14/03/1989",
    phone = "987-654-321",
    bloodType = "O+",
    allergies = listOf(Allergy("allergy_Penicilina", AllergyType.OTHER, "Penicilina", null)),
    sex = Sex.FEMALE,
)

private val previewServices = listOf(
    ServiceRef("svc-1", "Emergencia - Topico de Medicina"),
    ServiceRef("svc-2", "Medicina General"),
    ServiceRef("svc-3", "Psiquiatria (UHSMA)"),
)

private val previewPhysicians = listOf(
    UserRef("usr-1", "Anita Patel"),
    UserRef("usr-2", "Marco Reyes"),
)

private val previewForm = AdmisionUiState(
    isLoading = false,
    patient = previewPatient,
    services = previewServices,
    physicians = previewPhysicians,
    service = previewServices[2],
    beds = listOf(BedRef("bed-1", "03"), BedRef("bed-2", "07"), BedRef("bed-3", "12")),
)

@Composable
private fun AdmisionPreview(uiState: AdmisionUiState, isAdmin: Boolean = false) {
    HirshTheme {
        AdmisionScreenContent(
            uiState = uiState,
            onCancel = {},
            onServicioChange = {},
            onCamaChange = {},
            onMedicoResponsableChange = {},
            onMotivoChange = {},
            onRegister = {},
            onAddServices = {}.takeIf { isAdmin },
            onAddBeds = { _: String -> }.takeIf { isAdmin },
            onAddPhysicians = {}.takeIf { isAdmin },
        )
    }
}

/** A service picked, so its available beds are offered; bed and physician still to choose. */
@PreviewResponsive
@Composable
private fun AdmisionScreenPreview() = AdmisionPreview(previewForm)

@PreviewResponsive
@Composable
private fun AdmisionActiveStayPreview() = AdmisionPreview(previewForm.copy(hasActiveHospitalization = true))

/** A refused submit: each invalid field says how to fix it. */
@PreviewResponsive
@Composable
private fun AdmisionInvalidPreview() = AdmisionPreview(
    previewForm.copy(fieldErrors = FormErrors(mapOf(AdmisionField.BED to REQUIRED_CHOICE, AdmisionField.PHYSICIAN to REQUIRED_CHOICE))),
)

private val previewNothingRegistered =
    previewForm.copy(services = emptyList(), physicians = emptyList(), service = null, beds = emptyList())

/** Nothing registered yet: a doctor is told whom to ask. */
@PreviewResponsive
@Composable
private fun AdmisionNothingRegisteredPreview() = AdmisionPreview(previewNothingRegistered)

/** The same for an administrator, who gets links to register it. */
@PreviewResponsive
@Composable
private fun AdmisionNothingRegisteredAdminPreview() = AdmisionPreview(previewNothingRegistered, isAdmin = true)

@PreviewResponsive
@Composable
private fun AdmisionNoBedsPreview() = AdmisionPreview(previewForm.copy(beds = emptyList(), registeredBeds = 0), isAdmin = true)

@PreviewResponsive
@Composable
private fun AdmisionBedsTakenPreview() = AdmisionPreview(previewForm.copy(beds = emptyList(), registeredBeds = 4))
