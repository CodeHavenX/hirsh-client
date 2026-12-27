package com.cramsan.hirsh.ui.screens.services

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cramsan.hirsh.model.Bed
import com.cramsan.hirsh.model.ClinicalService
import com.cramsan.hirsh.model.ServiceDetails
import com.cramsan.hirsh.model.ServiceType
import com.cramsan.hirsh.network.ApiError
import com.cramsan.hirsh.network.ApiException
import com.cramsan.hirsh.repository.FacilityRepository
import com.cramsan.hirsh.ui.components.LoadError
import com.cramsan.hirsh.ui.components.toLoadError
import com.cramsan.hirsh.ui.forms.FormErrors
import com.cramsan.hirsh.ui.forms.failedChecks
import com.cramsan.hirsh.ui.forms.maxLength
import com.cramsan.hirsh.ui.forms.requiredChoice
import com.cramsan.hirsh.ui.forms.requiredText
import com.cramsan.hirsh.ui.forms.toFieldErrors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ServiceForm(
    val name: String = "",
    val code: String = "",
    val type: ServiceType? = null,
    val location: String = "",
    val bedCapacity: String = "",
)

/** The fields of the service dialog that can be invalid, in screen order. */
enum class ServiceField(internal val value: (ServiceForm) -> Any?) {
    NAME({ it.name }),
    CODE({ it.code }),
    TYPE({ it.type }),
    LOCATION({ it.location }),
    BED_CAPACITY({ it.bedCapacity }),
}

sealed class ServiceDialog {
    data object None : ServiceDialog()

    /** Creates a service, or edits [service] when there is one. */
    data class Edit(
        val service: ClinicalService? = null,
        val form: ServiceForm = service.toForm(),
        val error: String? = null,
        val fieldErrors: FormErrors<ServiceField> = FormErrors(),
        val isSaving: Boolean = false,
    ) : ServiceDialog()
    data class Deactivate(val service: ClinicalService, val isSaving: Boolean = false) : ServiceDialog()
}

data class ServicesUiState(
    val isLoading: Boolean = true,
    val loadError: LoadError? = null,
    val services: List<ClinicalService> = emptyList(),
    val beds: Map<String, List<Bed>> = emptyMap(),
    val dialog: ServiceDialog = ServiceDialog.None,
    /** A failed status change; the service form reports its own errors. */
    val error: String? = null,
)

internal const val DUPLICATE_CODE_ERROR = "Ya existe un servicio con ese codigo"
internal const val INVALID_CAPACITY_ERROR = "Ingresa un numero entero, por ejemplo 24"
internal const val CAPACITY_REMOVED_ERROR = "Este dato se puede cambiar, pero no quitar"
private const val NAME_MAX_LENGTH = 150
private const val CODE_MAX_LENGTH = 20
private const val LOCATION_MAX_LENGTH = 100
private const val MAX_CAPACITY = 9999

/** `CreateServiceRequest`'s and `PatchServiceRequest`'s names for the dialog's fields. */
private val BACKEND_FIELDS = mapOf(
    "name" to ServiceField.NAME,
    "code" to ServiceField.CODE,
    "type" to ServiceField.TYPE,
    "physicalLocation" to ServiceField.LOCATION,
    "bedCapacity" to ServiceField.BED_CAPACITY,
)

private fun ClinicalService?.toForm(): ServiceForm = if (this == null) {
    ServiceForm()
} else {
    ServiceForm(details.name, code, details.type, details.location, details.bedCapacity?.toString().orEmpty())
}

class ServicesViewModel(
    private val facilityRepository: FacilityRepository,
) : ViewModel() {

    private data class Local(
        val isLoading: Boolean = true,
        val loadError: LoadError? = null,
        val dialog: ServiceDialog = ServiceDialog.None,
        val error: String? = null,
    )

    private val local = MutableStateFlow(Local())
    private var loadJob: Job? = null

    val uiState: StateFlow<ServicesUiState> = combine(
        facilityRepository.services,
        facilityRepository.beds,
        local,
    ) { services, beds, local ->
        ServicesUiState(local.isLoading, local.loadError, services, beds, local.dialog, local.error)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ServicesUiState())

    /** Runs each time the screen opens: admissions and discharges elsewhere change the bed counts. */
    fun load() {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            try {
                facilityRepository.refresh()
                local.update { it.copy(isLoading = false, loadError = null) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                local.update { it.copy(isLoading = false, loadError = e.toLoadError()) }
            }
        }
    }

    fun retry() {
        local.update { it.copy(isLoading = true, loadError = null) }
        load()
    }

    fun openAddDialog() = setDialog(ServiceDialog.Edit())

    fun openEditDialog(service: ClinicalService) = setDialog(ServiceDialog.Edit(service))

    fun openDeactivateDialog(service: ClinicalService) = setDialog(ServiceDialog.Deactivate(service))

    fun closeDialog() = setDialog(ServiceDialog.None)

    fun onFormChange(form: ServiceForm) = updateDialog<ServiceDialog.Edit> {
        val changed = ServiceField.entries.filter { field -> field.value(it.form) != field.value(form) }
        it.copy(form = form, error = null, fieldErrors = it.fieldErrors.without(*changed.toTypedArray()))
    }

    fun confirmEdit() {
        val dialog = local.value.dialog as? ServiceDialog.Edit ?: return
        if (dialog.isSaving) return
        val form = dialog.form
        val type = form.type
        val failed = check(dialog)
        if (failed.isNotEmpty() || type == null) {
            updateDialog<ServiceDialog.Edit> { it.copy(error = null, fieldErrors = it.fieldErrors.refused(failed)) }
            return
        }
        val details = ServiceDetails(form.name.trim(), type, form.location.trim(), form.bedCapacity.trim().toIntOrNull())
        updateDialog<ServiceDialog.Edit> { it.copy(isSaving = true, error = null, fieldErrors = FormErrors()) }
        viewModelScope.launch {
            try {
                if (dialog.service == null) {
                    facilityRepository.addService(form.code.trim(), details)
                } else {
                    facilityRepository.updateService(dialog.service.id, details)
                }
                closeDialog()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val apiError = (e as? ApiException)?.error
                val rejected = when (apiError) {
                    is ApiError.Conflict -> mapOf(ServiceField.CODE to DUPLICATE_CODE_ERROR)
                    is ApiError.Validation -> apiError.toFieldErrors(BACKEND_FIELDS)
                    else -> emptyMap()
                }
                val message = if (dialog.service == null) "No se pudo crear el servicio" else "No se pudieron guardar los cambios"
                updateDialog<ServiceDialog.Edit> {
                    it.copy(
                        isSaving = false,
                        error = message.takeIf { rejected.isEmpty() },
                        fieldErrors = it.fieldErrors.refused(rejected),
                    )
                }
            }
        }
    }

    private fun check(dialog: ServiceDialog.Edit): Map<ServiceField, String> {
        val form = dialog.form
        return failedChecks(
            ServiceField.NAME to (requiredText(form.name) ?: maxLength(form.name, NAME_MAX_LENGTH)),
            ServiceField.CODE to (requiredText(form.code) ?: maxLength(form.code, CODE_MAX_LENGTH)).takeIf { dialog.service == null },
            ServiceField.TYPE to requiredChoice(form.type),
            ServiceField.LOCATION to maxLength(form.location, LOCATION_MAX_LENGTH),
            ServiceField.BED_CAPACITY to checkCapacity(form.bedCapacity.trim(), dialog.service?.details?.bedCapacity),
        )
    }

    /** The API reads a missing capacity as "leave it", so one already saved can't be cleared. */
    private fun checkCapacity(value: String, saved: Int?): String? = when {
        value.isEmpty() -> CAPACITY_REMOVED_ERROR.takeIf { saved != null }
        value.toIntOrNull() in 1..MAX_CAPACITY -> null
        else -> INVALID_CAPACITY_ERROR
    }

    fun confirmDeactivate() {
        val dialog = local.value.dialog as? ServiceDialog.Deactivate ?: return
        if (dialog.isSaving) return
        setDialog(dialog.copy(isSaving = true))
        viewModelScope.launch {
            setActive(dialog.service, false, "No se pudo desactivar el servicio")
            closeDialog()
        }
    }

    fun reactivate(service: ClinicalService) {
        viewModelScope.launch { setActive(service, true, "No se pudo reactivar el servicio") }
    }

    private suspend fun setActive(service: ClinicalService, active: Boolean, failure: String) {
        val error = try {
            facilityRepository.setServiceActive(service.id, active)
            null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            failure
        }
        local.update { it.copy(error = error) }
    }

    private fun setDialog(dialog: ServiceDialog) = local.update { it.copy(dialog = dialog) }

    private inline fun <reified T : ServiceDialog> updateDialog(crossinline transform: (T) -> T) = local.update {
        val dialog = it.dialog
        if (dialog is T) it.copy(dialog = transform(dialog)) else it
    }
}
