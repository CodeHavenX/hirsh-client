package com.cramsan.hirsh

import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.cramsan.cmpbridge.DesktopBridgeServer
import com.cramsan.hirsh.di.initKoin
import com.cramsan.hirsh.ui.forms.LeaveDialog
import com.cramsan.hirsh.ui.forms.LeaveGuard
import com.cramsan.hirsh.ui.forms.UnsavedForms
import com.cramsan.hirsh.ui.theme.HirshTheme

fun main() {
    initKoin()
    application {
        // Compose Desktop's own default (800x600) is narrower than AppScaffold's 900dp
        // narrow-nav breakpoint, so the app would open with the sidebar collapsed behind the
        // hamburger toggle on first launch -- not the intended default for a normal desktop
        // window. 1280x800 matches this project's own PreviewResponsive "Desktop" canvas size.
        val windowState = rememberWindowState(size = DpSize(1280.dp, 800.dp))
        val unsavedForms = remember { UnsavedForms() }
        val closing = remember { LeaveGuard() }
        val onCloseRequest = {
            closing.hasUnsavedChanges = unsavedForms.any
            closing.leave(::exitApplication)
        }
        Window(onCloseRequest = onCloseRequest, title = "HISS", state = windowState) {
            val scope = rememberCoroutineScope()
            DesktopBridgeServer.startIfEnabled(window, scope)
            App(unsavedForms)
            HirshTheme { LeaveDialog(closing) }
        }
    }
}
