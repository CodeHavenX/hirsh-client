package com.cramsan.hirsh.ui.screens.accesshistory

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cramsan.hirsh.model.AccessLogEntry
import com.cramsan.hirsh.repository.AccessLogRepository
import com.cramsan.hirsh.ui.components.LoadError
import com.cramsan.hirsh.ui.components.toLoadError
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update

data class AccessHistoryUiState(
    val isLoading: Boolean = true,
    /** The most recent entries, newest first -- only the first page (see [AccessLogRepository]). */
    val entries: List<AccessLogEntry> = emptyList(),
    val totalEntries: Long = 0,
    val loadError: LoadError? = null,
)

/** Who accessed which record, across all patients: the auditors' home page. */
@OptIn(ExperimentalCoroutinesApi::class)
class AccessHistoryViewModel(private val accessLogRepository: AccessLogRepository) : ViewModel() {

    /** Bumped by [retry] to read again. */
    private val attempt = MutableStateFlow(0)

    val uiState: StateFlow<AccessHistoryUiState> = attempt
        .flatMapLatest {
            accessLogRepository.getAccessLog()
                .map { AccessHistoryUiState(isLoading = false, entries = it.entries, totalEntries = it.totalEntries) }
                .onStart { emit(AccessHistoryUiState(isLoading = true)) }
                .catch { emit(AccessHistoryUiState(isLoading = false, loadError = it.toLoadError())) }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AccessHistoryUiState())

    fun retry() {
        attempt.update { it + 1 }
    }
}
