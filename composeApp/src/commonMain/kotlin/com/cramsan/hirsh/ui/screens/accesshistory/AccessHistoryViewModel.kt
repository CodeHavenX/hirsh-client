package com.cramsan.hirsh.ui.screens.accesshistory

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cramsan.hirsh.model.AccessAction
import com.cramsan.hirsh.model.AccessLogEntry
import com.cramsan.hirsh.model.AccessLogFilter
import com.cramsan.hirsh.repository.ACCESS_LOG_PAGE_SIZE
import com.cramsan.hirsh.repository.AccessLogRepository
import com.cramsan.hirsh.ui.components.LoadError
import com.cramsan.hirsh.ui.components.toLoadError
import com.cramsan.hirsh.ui.forms.date
import com.cramsan.hirsh.ui.forms.toDisplayDate
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update

data class AccessHistoryUiState(
    val isLoading: Boolean = true,
    /** The [page]th of the entries that [filter] lets through, newest first. */
    val entries: List<AccessLogEntry> = emptyList(),
    val totalEntries: Long = 0,
    val loadError: LoadError? = null,
    val filter: AccessLogFilter = AccessLogFilter(),
    /** The dates as they are being typed. They filter once complete. */
    val from: String = "",
    val to: String = "",
    val page: Int = 0,
) {
    val fromError: String? get() = date(from)
    val toError: String? get() = date(to)
    val firstEntry: Int get() = page * ACCESS_LOG_PAGE_SIZE + 1
    val lastEntry: Int get() = page * ACCESS_LOG_PAGE_SIZE + entries.size
    val hasPrevious: Boolean get() = page > 0
    val hasNext: Boolean get() = !isLoading && (page + 1L) * ACCESS_LOG_PAGE_SIZE < totalEntries
}

private data class Query(
    val filter: AccessLogFilter = AccessLogFilter(),
    val from: String = "",
    val to: String = "",
    val page: Int = 0,
    /** Bumped to read again. */
    val attempt: Int = 0,
)

/** Who accessed which record, across all patients: the auditors' home page. */
@OptIn(ExperimentalCoroutinesApi::class)
class AccessHistoryViewModel(private val accessLogRepository: AccessLogRepository) : ViewModel() {

    private val query = MutableStateFlow(Query())

    val uiState: StateFlow<AccessHistoryUiState> = query
        .distinctUntilChangedBy { Triple(it.filter, it.page, it.attempt) }
        .flatMapLatest { asked ->
            accessLogRepository.getAccessLog(asked.filter, asked.page)
                .map { AccessHistoryUiState(isLoading = false, entries = it.entries, totalEntries = it.totalEntries) }
                .onStart { emit(AccessHistoryUiState(isLoading = true)) }
                .catch { emit(AccessHistoryUiState(isLoading = false, loadError = it.toLoadError())) }
        }
        .combine(query) { result, query -> result.copy(filter = query.filter, from = query.from, to = query.to, page = query.page) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AccessHistoryUiState())

    fun retry() = query.update { it.copy(attempt = it.attempt + 1) }

    fun showNext() {
        if (uiState.value.hasNext) query.update { it.copy(page = it.page + 1) }
    }

    fun showPrevious() {
        if (uiState.value.hasPrevious) query.update { it.copy(page = it.page - 1) }
    }

    fun filterByAction(action: AccessAction?) = changeFilter { it.copy(action = action) }

    fun filterByUser(userId: String?) = changeFilter { it.copy(userId = userId) }

    fun filterByPatient(patientId: String?) = changeFilter { it.copy(patientId = patientId) }

    fun onFromChange(value: String) {
        query.update { it.copy(from = value) }
        changeFilter { it.copy(from = value.toDisplayDate()) }
    }

    fun onToChange(value: String) {
        query.update { it.copy(to = value) }
        changeFilter { it.copy(to = value.toDisplayDate()) }
    }

    private fun changeFilter(change: (AccessLogFilter) -> AccessLogFilter) = query.update {
        val changed = change(it.filter)
        if (changed == it.filter) it else it.copy(filter = changed, page = 0)
    }
}
