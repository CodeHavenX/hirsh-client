package com.cramsan.hirsh

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.window.ComposeViewport
import com.cramsan.hirsh.di.initKoin
import com.cramsan.hirsh.ui.forms.UnsavedForms
import kotlinx.browser.document
import kotlinx.browser.window

@OptIn(ExperimentalComposeUiApi::class)
fun main() {
    initKoin()
    val unsavedForms = UnsavedForms()
    ComposeViewport(document.body!!) {
        if (unsavedForms.any) AskBeforeLeavingThePage()
        App(unsavedForms)
    }
}

/**
 * Has the browser ask, in words of its own, before the tab is closed, reloaded or left with the back
 * button. Only while needed: a page with such a handler can't be kept ready for coming back to it.
 */
@Composable
private fun AskBeforeLeavingThePage() = DisposableEffect(Unit) {
    // Any answer but null makes the browser ask.
    window.onbeforeunload = { "" }
    onDispose { window.onbeforeunload = null }
}
