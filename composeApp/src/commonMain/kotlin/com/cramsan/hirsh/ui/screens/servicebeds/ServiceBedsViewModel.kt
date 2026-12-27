package com.cramsan.hirsh.ui.screens.servicebeds

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cramsan.hirsh.model.Bed
import com.cramsan.hirsh.model.BedStatus
import com.cramsan.hirsh.model.ClinicalService
import com.cramsan.hirsh.network.ApiError
import com.cramsan.hirsh.network.ApiException
import com.cramsan.hirsh.repository.FacilityRepository
import com.cramsan.hirsh.ui.components.LoadError
import com.cramsan.hirsh.ui.components.toLoadError
import com.cramsan.hirsh.ui.forms.REQUIRED_TEXT
import com.cramsan.hirsh.ui.forms.maxLength
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AddBedsDialog(
    /** As typed; see [parseBedNumbers]. */
    val numbers: String = "",
    /** What's wrong with [numbers]. */
    val fieldError: String? = null,
    /** Why saving stopped. */
    val error: String? = null,
    val isSaving: Boolean = false,
)

data class ServiceBedsUiState(
    val isLoading: Boolean = true,
    val loadError: LoadError? = null,
    val service: ClinicalService? = null,
    val beds: List<Bed> = emptyList(),
    val dialog: AddBedsDialog? = null,
    /** A failed status change. */
    val error: String? = null,
)

internal const val INVALID_RANGE_ERROR = "Escribe el rango de menor a mayor, con $MAX_BEDS_AT_ONCE camas como maximo"
internal const val BED_CHANGED_ERROR = "La cama ya no esta como se mostraba. La lista se actualizo"
private const val BED_NUMBER_MAX_LENGTH = 20

class ServiceBedsViewModel(
    private val facilityRepository: FacilityRepository,
) : ViewModel() {

    private data class Local(
        val serviceId: String? = null,
        val isLoading: Boolean = true,
        val loadError: LoadError? = null,
        val dialog: AddBedsDialog? = null,
        val error: String? = null,
    )

    private val local = MutableStateFlow(Local())
    private var loadJob: Job? = null

    val uiState: StateFlow<ServiceBedsUiState> = combine(
        facilityRepository.services,
        facilityRepository.beds,
        local,
    ) { services, beds, local ->
        ServiceBedsUiState(
            isLoading = local.isLoading,
            loadError = local.loadError,
            service = services.find { it.id == local.serviceId },
            beds = beds[local.serviceId].orEmpty(),
            dialog = local.dialog,
            error = local.error,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ServiceBedsUiState())

    /** Runs each time the screen opens: admissions and discharges elsewhere change the beds. */
    fun load(serviceId: String) {
        local.value = Local(serviceId)
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            try {
                // Opened straight from the admission form, the services haven't been loaded.
                if (facilityRepository.services.value.none { it.id == serviceId }) {
                    facilityRepository.refresh()
                } else {
                    facilityRepository.refreshBeds(serviceId)
                }
                local.update { it.copy(isLoading = false) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                local.update { it.copy(isLoading = false, loadError = e.toLoadError()) }
            }
        }
    }

    fun retry() {
        local.value.serviceId?.let(::load)
    }

    fun setStatus(bed: Bed, status: BedStatus) {
        val serviceId = local.value.serviceId ?: return
        viewModelScope.launch {
            val error = try {
                facilityRepository.setBedStatus(serviceId, bed.id, status)
                null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Only an occupied bed is refused: someone was admitted into it since the list was loaded.
                if (e.isConflict() && reloadBeds(serviceId)) BED_CHANGED_ERROR else "No se pudo cambiar el estado de la cama ${bed.number}"
            }
            local.update { it.copy(error = error) }
        }
    }

    fun openAddDialog() = local.update { it.copy(dialog = AddBedsDialog()) }

    /** Stays open while saving, which can't be undone: closing would hide which beds were left out. */
    fun closeDialog() = local.update { if (it.dialog?.isSaving == true) it else it.copy(dialog = null) }

    fun onNumbersChange(value: String) = updateDialog { it.copy(numbers = value, fieldError = null, error = null) }

    /**
     * The API creates one bed per request. If one fails, those before it stay created and the field
     * is left with the ones still missing, so confirming again carries on from there.
     */
    fun confirmAdd() {
        val serviceId = local.value.serviceId ?: return
        val dialog = local.value.dialog ?: return
        if (dialog.isSaving) return
        val numbers = parseBedNumbers(dialog.numbers)
        val fieldError = check(serviceId, numbers)
        if (numbers == null || fieldError != null) {
            updateDialog { it.copy(fieldError = fieldError, error = null) }
            return
        }
        updateDialog { it.copy(isSaving = true, fieldError = null, error = null) }
        viewModelScope.launch {
            var added = 0
            try {
                numbers.forEach {
                    facilityRepository.addBed(serviceId, it)
                    added++
                }
                local.update { it.copy(dialog = null) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val missing = numbers.drop(added)
                val failure = "No se pudo agregar la cama ${missing.first()}"
                // Someone else added that number: with the list reloaded, the usual check explains it.
                val duplicate = if (e.isConflict() && reloadBeds(serviceId)) check(serviceId, missing) else null
                updateDialog {
                    AddBedsDialog(
                        numbers = if (added == 0) it.numbers else missing.joinToString(", "),
                        fieldError = duplicate,
                        error = when {
                            added > 0 -> "Se agregaron $added de ${numbers.size} camas. Quedan las del campo"
                            duplicate == null -> failure
                            else -> null
                        },
                    )
                }
            }
        }
    }

    private fun check(serviceId: String, numbers: List<String>?): String? {
        if (numbers == null) return INVALID_RANGE_ERROR
        if (numbers.isEmpty()) return REQUIRED_TEXT
        val existing = facilityRepository.beds.value[serviceId].orEmpty().map { it.number }.toSet()
        val taken = numbers.filter { it in existing }
        if (taken.isNotEmpty()) return "Ya existe en este servicio: ${taken.joinToString(", ")}"
        return numbers.firstNotNullOfOrNull { maxLength(it, BED_NUMBER_MAX_LENGTH) }
    }

    private suspend fun reloadBeds(serviceId: String): Boolean = try {
        facilityRepository.refreshBeds(serviceId)
        true
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        false
    }

    private fun Exception.isConflict() = (this as? ApiException)?.error is ApiError.Conflict

    private inline fun updateDialog(crossinline transform: (AddBedsDialog) -> AddBedsDialog) =
        local.update { it.copy(dialog = it.dialog?.let(transform)) }
}
