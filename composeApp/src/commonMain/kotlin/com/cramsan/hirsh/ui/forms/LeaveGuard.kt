package com.cramsan.hirsh.ui.forms

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateSetOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.cramsan.hirsh.ui.components.instantDialogProperties

/**
 * Asks before an action that loses what was typed in a form. A ViewModel so that it lives as long as
 * the form's page does, also while another page is open on top of it.
 */
class LeaveGuard(private val unsavedForms: UnsavedForms = UnsavedForms()) : ViewModel() {
    var hasUnsavedChanges = false
        set(value) {
            field = value
            unsavedForms.set(this, value)
        }

    private var pending by mutableStateOf<(() -> Unit)?>(null)
    val isAsking: Boolean get() = pending != null

    /** Runs [action] at once if there is nothing to lose; otherwise once the user confirms it. */
    fun leave(action: () -> Unit) {
        if (hasUnsavedChanges) pending = action else action()
    }

    fun stay() {
        pending = null
    }

    fun confirm() {
        val action = pending ?: return
        pending = null
        action()
    }

    override fun onCleared() {
        hasUnsavedChanges = false
    }
}

/**
 * The forms with something to lose on every open page, those underneath another one included: what
 * leaving the app itself would lose. Each platform asks in its own way before it closes.
 */
class UnsavedForms {
    private val guards = mutableStateSetOf<LeaveGuard>()
    val any: Boolean get() = guards.isNotEmpty()

    internal fun set(guard: LeaveGuard, hasUnsavedChanges: Boolean) {
        if (hasUnsavedChanges) guards += guard else guards -= guard
    }
}

val LocalUnsavedForms = staticCompositionLocalOf { UnsavedForms() }

/** The guard of the page [owner] belongs to: every call for the same page gets the same one. */
@Composable
fun leaveGuard(owner: ViewModelStoreOwner = checkNotNull(LocalViewModelStoreOwner.current)): LeaveGuard {
    val unsavedForms = LocalUnsavedForms.current
    return viewModel(owner) { LeaveGuard(unsavedForms) }
}

/**
 * Makes [guard] protect the form calling this. [onBack] is what its close button does, for the
 * system's back button and the Esc key, which would otherwise close the page without asking.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Suppress("DEPRECATION") // Its replacement needs a newer androidx.activity than the Android app has.
@Composable
fun GuardUnsavedChanges(guard: LeaveGuard, hasUnsavedChanges: Boolean, onBack: () -> Unit) {
    SideEffect { guard.hasUnsavedChanges = hasUnsavedChanges }
    BackHandler(enabled = hasUnsavedChanges) { guard.leave(onBack) }
    LeaveDialog(guard)
}

@Composable
fun LeaveDialog(guard: LeaveGuard) {
    if (!guard.isAsking) return
    AlertDialog(
        onDismissRequest = guard::stay,
        properties = instantDialogProperties(),
        title = { Text("Hay datos sin guardar") },
        text = { Text("Si continuas, se perdera lo que escribiste y no guardaste.") },
        confirmButton = {
            TextButton(onClick = guard::confirm, modifier = Modifier.testTag("leave_confirm_button")) {
                Text("Continuar sin guardar")
            }
        },
        dismissButton = {
            TextButton(onClick = guard::stay, modifier = Modifier.testTag("leave_cancel_button")) {
                Text("Seguir editando")
            }
        },
    )
}
