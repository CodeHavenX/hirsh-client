package com.cramsan.hirsh.ui

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType

/** Presses and releases [key], the way a hardware keyboard does. */
@OptIn(InternalComposeUiApi::class)
internal fun ImageComposeScene.press(key: Key) {
    sendKeyEvent(KeyEvent(key, KeyEventType.KeyDown))
    sendKeyEvent(KeyEvent(key, KeyEventType.KeyUp))
    render()
}
