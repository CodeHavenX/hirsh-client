package com.cramsan.hirsh

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.cramsan.hirsh.repository.ServerRepository
import com.cramsan.hirsh.ui.forms.LocalUnsavedForms
import com.cramsan.hirsh.ui.forms.UnsavedForms
import com.cramsan.hirsh.ui.navigation.AppNavHost
import com.cramsan.hirsh.ui.screens.serversetup.ServerSetupScreen
import com.cramsan.hirsh.ui.theme.HirshTheme
import org.koin.compose.koinInject

/**
 * Nothing past the setup screen can work without a server, so it comes before any navigation.
 * [unsavedForms] tells whoever shows the app whether closing it would lose something.
 */
@Composable
fun App(unsavedForms: UnsavedForms = remember { UnsavedForms() }, serverRepository: ServerRepository = koinInject()) {
    val server by serverRepository.server.collectAsState()
    var isChangingServer by remember { mutableStateOf(false) }

    HirshTheme {
        val current = server
        if (current == null || isChangingServer) {
            ServerSetupScreen(
                onConnected = { isChangingServer = false },
                onCancel = if (current == null) null else ({ isChangingServer = false }),
            )
        } else {
            CompositionLocalProvider(LocalUnsavedForms provides unsavedForms) {
                AppNavHost(
                    server = current.origin,
                    onChangeServer = if (current.canChange) ({ isChangingServer = true }) else null,
                )
            }
        }
    }
}
