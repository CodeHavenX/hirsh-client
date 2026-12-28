package com.cramsan.hirsh.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.sp
import com.cramsan.hirsh.model.AccessLogEntry
import com.cramsan.hirsh.model.shortPatientId
import com.cramsan.hirsh.model.shortUserId
import com.cramsan.hirsh.model.toDisplayLabel
import com.cramsan.hirsh.ui.theme.HissAccent
import com.cramsan.hirsh.ui.theme.HissInk2

private val CellFontSize = 13.sp

/**
 * A list of accesses. Given [onUserClick] or [onPatientClick], the ids in that column can be clicked, for listing
 * only theirs. The patient's column is left out without [onPatientClick], as in the trail of a single one.
 */
@Composable
fun AccessLogTable(
    entries: List<AccessLogEntry>,
    onUserClick: ((userId: String) -> Unit)? = null,
    onPatientClick: ((patientId: String) -> Unit)? = null,
) = DataTable(
    columns = accessLogColumns(onUserClick, onPatientClick),
    rows = entries,
    rowTestTag = { entry -> "history_row_${entry.id}" },
)

// "Usuario" and "Paciente" show shortened ids: the names take USER_MANAGE and PATIENT_READ, which auditors lack.
private fun accessLogColumns(
    onUserClick: ((String) -> Unit)?,
    onPatientClick: ((String) -> Unit)?,
): List<DataTableColumn<AccessLogEntry>> = buildList {
    add(
        DataTableColumn(label = "Fecha / Hora", weight = 1.3f) { entry ->
            Text(entry.occurredAt, fontFamily = FontFamily.Monospace, fontSize = 11.sp, color = HissInk2)
        },
    )
    add(
        DataTableColumn(label = "Usuario", weight = 0.8f) { entry ->
            IdCell(entry.shortUserId(), testTag = "history_user_${entry.id}", onClick = clickOn(entry.userId, onUserClick))
        },
    )
    if (onPatientClick != null) {
        add(
            DataTableColumn(label = "Paciente", weight = 0.8f) { entry ->
                IdCell(entry.shortPatientId(), testTag = "history_patient_${entry.id}", onClick = clickOn(entry.patientId, onPatientClick))
            },
        )
    }
    add(
        DataTableColumn(label = "Accion", weight = 1.4f) { entry ->
            Text(entry.action.toDisplayLabel(), fontSize = CellFontSize, fontWeight = FontWeight.SemiBold)
        },
    )
    add(
        DataTableColumn(label = "IP", weight = 1f) { entry ->
            Text(entry.sourceIp ?: "—", fontFamily = FontFamily.Monospace, fontSize = 11.sp, color = HissInk2)
        },
    )
}

private fun clickOn(id: String?, onClick: ((String) -> Unit)?): (() -> Unit)? = if (id == null || onClick == null) null else ({ onClick(id) })

@Composable
private fun IdCell(text: String, testTag: String, onClick: (() -> Unit)?) = Text(
    text,
    fontFamily = FontFamily.Monospace,
    fontSize = CellFontSize,
    color = if (onClick == null) Color.Unspecified else HissAccent,
    textDecoration = TextDecoration.Underline.takeIf { onClick != null },
    modifier = if (onClick == null) Modifier else Modifier.clickable(onClick = onClick).testTag(testTag),
)
