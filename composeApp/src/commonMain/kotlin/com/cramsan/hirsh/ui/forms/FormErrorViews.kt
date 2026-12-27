package com.cramsan.hirsh.ui.forms

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp

/** Scrolls [field] into view when a submit is refused and it is the first one to fix. */
@Composable
fun <F : Any> Modifier.revealWhenInvalid(errors: FormErrors<F>, field: F): Modifier {
    val requester = remember { BringIntoViewRequester() }
    LaunchedEffect(errors.attempt) {
        if (errors.firstInvalid == field && errors[field] != null) {
            // The error text, or the whole tab after a switch, isn't laid out until the next frame.
            withFrameNanos {}
            requester.bringIntoView()
        }
    }
    return bringIntoViewRequester(requester)
}

/** What stopped a submit: [error] for problems with the request itself, then how many fields to fix. */
@Composable
fun FormErrorSummary(errors: FormErrors<*>, error: String?, modifier: Modifier = Modifier) {
    val summary = errors.summary
    if (error == null && summary == null) return
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (error != null) Text(error, color = MaterialTheme.colorScheme.error)
        if (summary != null) {
            Text(summary, color = MaterialTheme.colorScheme.error, modifier = Modifier.testTag("form_error_summary"))
        }
    }
}
