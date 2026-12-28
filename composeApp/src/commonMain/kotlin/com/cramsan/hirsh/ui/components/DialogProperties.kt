package com.cramsan.hirsh.ui.components

import androidx.compose.ui.window.DialogProperties

/**
 * What every dialog of the app is opened with, so that it goes away at once. By default it fades out,
 * and until it has it still takes the clicks meant for the page underneath: those were lost.
 */
expect fun instantDialogProperties(usePlatformDefaultWidth: Boolean = true): DialogProperties
