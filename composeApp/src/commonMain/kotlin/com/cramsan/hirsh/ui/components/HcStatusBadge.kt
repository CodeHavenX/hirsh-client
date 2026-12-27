package com.cramsan.hirsh.ui.components

import androidx.compose.runtime.Composable
import com.cramsan.hirsh.model.HistoriaClinica
import com.cramsan.hirsh.model.completionCount
import com.cramsan.hirsh.model.statusLabel

/** A historia clinica's overall status, with how many of its sections are complete. */
@Composable
fun HcStatusBadge(historiaClinica: HistoriaClinica) {
    val (done, total) = historiaClinica.completionCount()
    val label = historiaClinica.statusLabel()
    val tone = when (label) {
        "Completa" -> BadgeTone.Done
        "Borrador" -> BadgeTone.Off
        else -> BadgeTone.Progress
    }
    StatusBadge(text = "$label · $done/$total secciones", tone = tone)
}
