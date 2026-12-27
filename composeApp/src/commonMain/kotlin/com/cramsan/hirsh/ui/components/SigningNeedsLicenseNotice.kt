package com.cramsan.hirsh.ui.components

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag

/** Shown on an unsigned document to someone whose role signs but whose account has no CMP number. */
@Composable
fun SigningNeedsLicenseNotice(modifier: Modifier = Modifier) {
    Text(
        "Para firmar, tu cuenta necesita un numero de colegiatura (CMP). Pide a un administrador que lo agregue en Cuentas.",
        color = MaterialTheme.colorScheme.error,
        style = MaterialTheme.typography.bodyMedium,
        modifier = modifier.testTag("sign_needs_license"),
    )
}
