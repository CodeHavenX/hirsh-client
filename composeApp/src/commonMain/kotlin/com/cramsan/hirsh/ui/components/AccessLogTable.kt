package com.cramsan.hirsh.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cramsan.hirsh.model.AccessLogEntry
import com.cramsan.hirsh.model.shortPatientId
import com.cramsan.hirsh.model.shortUserId
import com.cramsan.hirsh.model.toDisplayLabel
import com.cramsan.hirsh.repository.ACCESS_LOG_PAGE_SIZE
import com.cramsan.hirsh.ui.theme.HissInk2

private val CellFontSize = 13.sp

/** The newest accesses, with a note when the server has more. [showPatient] is for a trail that spans patients. */
@Composable
fun AccessLogTable(entries: List<AccessLogEntry>, totalEntries: Long, showPatient: Boolean = false) {
    Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
        if (totalEntries > entries.size) {
            Text(
                "Mostrando los $ACCESS_LOG_PAGE_SIZE accesos mas recientes de $totalEntries.",
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                color = HissInk2,
                modifier = Modifier.testTag("history_truncated_note"),
            )
        }
        DataTable(
            columns = accessLogColumns(showPatient),
            rows = entries,
            rowTestTag = { entry -> "history_row_${entry.id}" },
        )
    }
}

// "Usuario" and "Paciente" show shortened ids: the names take USER_MANAGE and PATIENT_READ, which auditors lack.
private fun accessLogColumns(showPatient: Boolean): List<DataTableColumn<AccessLogEntry>> = buildList {
    add(
        DataTableColumn(label = "Fecha / Hora", weight = 1.3f) { entry ->
            Text(entry.occurredAt, fontFamily = FontFamily.Monospace, fontSize = 11.sp, color = HissInk2)
        },
    )
    add(
        DataTableColumn(label = "Usuario", weight = 0.8f) { entry ->
            Text(entry.shortUserId(), fontFamily = FontFamily.Monospace, fontSize = CellFontSize)
        },
    )
    if (showPatient) {
        add(
            DataTableColumn(label = "Paciente", weight = 0.8f) { entry ->
                Text(entry.shortPatientId(), fontFamily = FontFamily.Monospace, fontSize = CellFontSize)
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
