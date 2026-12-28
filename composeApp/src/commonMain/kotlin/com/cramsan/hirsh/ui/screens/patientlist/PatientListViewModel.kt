package com.cramsan.hirsh.ui.screens.patientlist

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cramsan.hirsh.model.Patient
import com.cramsan.hirsh.repository.PatientRepository
import com.cramsan.hirsh.repository.matches
import com.cramsan.hirsh.ui.components.LoadError
import com.cramsan.hirsh.ui.components.toLoadError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class PatientListUiState(
    val isLoading: Boolean = true,
    val patients: List<Patient> = emptyList(),
    val query: String = "",
    val loadError: LoadError? = null,
    /** The server hasn't answered the query yet, so it may still find someone. */
    val isSearching: Boolean = false,
    /** Why the server couldn't be asked, when [patients] are only the matches among those already loaded. */
    val incompleteSearch: LoadError? = null,
) {
    val hasNoMatches: Boolean
        get() = query.isNotBlank() && patients.isEmpty() && !isLoading && !isSearching && loadError == null
}

private const val SEARCH_DEBOUNCE_MS = 300L

/** What the server answers to the query, on top of what the list has. */
private data class ServerSearch(val found: List<Patient> = emptyList(), val error: LoadError? = null, val isPending: Boolean = false)

class PatientListViewModel(private val patientRepository: PatientRepository) : ViewModel() {

    private val query = MutableStateFlow("")
    private val isRefreshing = MutableStateFlow(true)
    private val loadError = MutableStateFlow<LoadError?>(null)
    private val serverSearch = MutableStateFlow(ServerSearch())
    private var searchJob: Job? = null

    init {
        refresh()
    }

    val uiState: StateFlow<PatientListUiState> = combine(
        patientRepository.patients,
        query,
        isRefreshing,
        loadError,
        serverSearch,
    ) { patients, query, isRefreshing, loadError, serverSearch ->
        val filtered = if (query.isBlank()) {
            patients
        } else {
            (patients.filter { it.matches(query.trim()) } + serverSearch.found).distinctBy { it.id }
        }
        // A list already cached by an earlier visit shows straight away while it refreshes.
        PatientListUiState(
            isLoading = isRefreshing && patients.isEmpty(),
            patients = filtered,
            query = query,
            loadError = loadError ?: serverSearch.error.takeIf { filtered.isEmpty() },
            isSearching = serverSearch.isPending,
            incompleteSearch = serverSearch.error.takeIf { filtered.isNotEmpty() },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PatientListUiState())

    fun onQueryChange(newQuery: String) {
        query.value = newQuery
        search()
    }

    fun retry() {
        refresh()
        search()
    }

    /** Leaves the list alone: if loading it failed too, the error would take the place of the matches. */
    fun retrySearch() = search()

    private fun search() {
        searchJob?.cancel()
        val text = query.value.trim()
        serverSearch.value = ServerSearch(isPending = text.isNotEmpty())
        if (text.isEmpty()) return
        searchJob = viewModelScope.launch {
            delay(SEARCH_DEBOUNCE_MS)
            serverSearch.value = try {
                ServerSearch(found = patientRepository.search(text))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                ServerSearch(error = e.toLoadError())
            }
        }
    }

    // No-op for InMemoryPatientRepository (already fully populated); for KtorPatientRepository
    // this is what actually fetches the list from the real backend -- see
    // PatientRepository.refresh()'s own doc comment for why this is an explicit call here
    // rather than the repository launching its own background work.
    private fun refresh() {
        isRefreshing.value = true
        loadError.value = null
        viewModelScope.launch {
            try {
                patientRepository.refresh()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                loadError.value = e.toLoadError()
            } finally {
                isRefreshing.value = false
            }
        }
    }
}
