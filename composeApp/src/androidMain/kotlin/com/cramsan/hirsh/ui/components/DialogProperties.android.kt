package com.cramsan.hirsh.ui.components

import androidx.compose.ui.window.DialogProperties

/** Android's own dialogs stop taking touches as soon as they are dismissed. */
actual fun instantDialogProperties(usePlatformDefaultWidth: Boolean): DialogProperties =
    DialogProperties(usePlatformDefaultWidth = usePlatformDefaultWidth)
