package com.cramsan.hirsh.ui.screens.accesshistory

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cramsan.hirsh.model.AccessAction
import com.cramsan.hirsh.model.AccessLogFilter
import com.cramsan.hirsh.model.shortId
import com.cramsan.hirsh.model.toDisplayLabel
import com.cramsan.hirsh.ui.components.AccessLogTable
import com.cramsan.hirsh.ui.components.FieldLabel
import com.cramsan.hirsh.ui.components.FormTextField
import com.cramsan.hirsh.ui.components.LoadErrorMessage
import com.cramsan.hirsh.ui.components.NARROW_LAYOUT_WIDTH
import com.cramsan.hirsh.ui.components.ScreenMessage
import com.cramsan.hirsh.ui.components.ScreenTitle
import com.cramsan.hirsh.ui.components.SecondaryButton
import com.cramsan.hirsh.ui.components.SelectField
import com.cramsan.hirsh.ui.theme.HissInk2
import org.koin.compose.viewmodel.koinViewModel

private const val ANY_ACTION = "Todas"

/** Those the server can be asked for. */
private val ACTIONS = AccessAction.entries - AccessAction.OTHER

/** What the page can ask of [AccessHistoryViewModel]; previews leave them as no-ops. */
internal class AccessHistoryActions(
    val onRetry: () -> Unit = {},
    val onNext: () -> Unit = {},
    val onPrevious: () -> Unit = {},
    val onActionChange: (AccessAction?) -> Unit = {},
    val onUserChange: (String?) -> Unit = {},
    val onPatientChange: (String?) -> Unit = {},
    val onFromChange: (String) -> Unit = {},
    val onToChange: (String) -> Unit = {},
)

@Composable
fun AccessHistoryScreen(viewModel: AccessHistoryViewModel = koinViewModel()) {
    val uiState by viewModel.uiState.collectAsState()

    AccessHistoryScreenContent(
        uiState = uiState,
        actions = AccessHistoryActions(
            onRetry = viewModel::retry,
            onNext = viewModel::showNext,
            onPrevious = viewModel::showPrevious,
            onActionChange = viewModel::filterByAction,
            onUserChange = viewModel::filterByUser,
            onPatientChange = viewModel::filterByPatient,
            onFromChange = viewModel::onFromChange,
            onToChange = viewModel::onToChange,
        ),
    )
}

/** All rendering lives here, taking [uiState] as plain data, so `*Previews.kt` never needs a real ViewModel. */
@Composable
internal fun AccessHistoryScreenContent(uiState: AccessHistoryUiState, actions: AccessHistoryActions) {
    Column(modifier = Modifier.fillMaxSize().padding(24.dp)) {
        ScreenTitle("Registro de accesos", modifier = Modifier.testTag("access_history_title"))
        Column(
            modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(top = 16.dp).testTag("screen_scroll_container"),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Filters(uiState, actions)
            when {
                uiState.isLoading -> ScreenMessage("Cargando...")
                uiState.loadError != null -> LoadErrorMessage(uiState.loadError, onRetry = actions.onRetry)
                uiState.entries.isEmpty() -> Text(
                    if (uiState.filter == AccessLogFilter()) "Sin accesos registrados." else "Ningun acceso coincide con los filtros.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = HissInk2,
                    modifier = Modifier.testTag("history_empty"),
                )
                else -> {
                    SmallNote("Accesos ${uiState.firstEntry} a ${uiState.lastEntry} de ${uiState.totalEntries}", testTag = "access_history_range")
                    AccessLogTable(uiState.entries, onUserClick = actions.onUserChange, onPatientClick = actions.onPatientChange)
                    if (uiState.hasPrevious || uiState.hasNext) Pager(uiState, actions)
                }
            }
        }
    }
}

@Composable
private fun Filters(uiState: AccessHistoryUiState, actions: AccessHistoryActions) {
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        if (maxWidth < NARROW_LAYOUT_WIDTH) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ActionFilter(uiState.filter.action, actions.onActionChange)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { DateFilters(uiState, actions, Modifier.weight(1f)) }
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ActionFilter(uiState.filter.action, actions.onActionChange, modifier = Modifier.weight(1f))
                DateFilters(uiState, actions, Modifier.weight(1f))
            }
        }
    }
    // The server only filters by whole days in UTC, while the list shows the time here.
    SmallNote("Cada dia va de 00:00 a 24:00 en hora UTC (en Peru, desde las 19:00 del dia anterior).", testTag = "access_history_utc_note")
    val userId = uiState.filter.userId
    val patientId = uiState.filter.patientId
    if (userId == null && patientId == null) {
        SmallNote("Elige un usuario o un paciente de la lista para ver solo sus accesos.", testTag = "access_history_ids_note")
    } else {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            userId?.let {
                ClearButton("Quitar usuario ${shortId(it)}", testTag = "access_history_clear_user") { actions.onUserChange(null) }
            }
            patientId?.let {
                ClearButton("Quitar paciente ${shortId(it)}", testTag = "access_history_clear_patient") { actions.onPatientChange(null) }
            }
        }
    }
}

@Composable
private fun ActionFilter(selected: AccessAction?, onChange: (AccessAction?) -> Unit, modifier: Modifier = Modifier) = SelectField(
    label = { FieldLabel("Accion") },
    options = listOf(ANY_ACTION) + ACTIONS.map { it.toDisplayLabel() },
    selected = selected?.toDisplayLabel() ?: ANY_ACTION,
    onSelect = { label -> onChange(ACTIONS.firstOrNull { it.toDisplayLabel() == label }) },
    modifier = modifier,
    testTag = "access_history_action_field",
)

@Composable
private fun DateFilters(uiState: AccessHistoryUiState, actions: AccessHistoryActions, modifier: Modifier) {
    FormTextField(
        value = uiState.from,
        onValueChange = actions.onFromChange,
        label = { FieldLabel("Desde") },
        placeholder = "DD/MM/AAAA",
        error = uiState.fromError,
        modifier = modifier.testTag("access_history_from_field"),
    )
    FormTextField(
        value = uiState.to,
        onValueChange = actions.onToChange,
        label = { FieldLabel("Hasta") },
        placeholder = "DD/MM/AAAA",
        error = uiState.toError,
        modifier = modifier.testTag("access_history_to_field"),
    )
}

@Composable
private fun ClearButton(text: String, testTag: String, onClick: () -> Unit) =
    SecondaryButton(text, onClick = onClick, modifier = Modifier.testTag(testTag))

@Composable
private fun Pager(uiState: AccessHistoryUiState, actions: AccessHistoryActions) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        SecondaryButton(
            "‹ Mas recientes",
            onClick = actions.onPrevious,
            enabled = uiState.hasPrevious,
            modifier = Modifier.testTag("access_history_previous_button"),
        )
        SecondaryButton(
            "Mas antiguos ›",
            onClick = actions.onNext,
            enabled = uiState.hasNext,
            modifier = Modifier.testTag("access_history_next_button"),
        )
    }
}

@Composable
private fun SmallNote(text: String, testTag: String) =
    Text(text, fontFamily = FontFamily.Monospace, fontSize = 11.sp, color = HissInk2, modifier = Modifier.testTag(testTag))
