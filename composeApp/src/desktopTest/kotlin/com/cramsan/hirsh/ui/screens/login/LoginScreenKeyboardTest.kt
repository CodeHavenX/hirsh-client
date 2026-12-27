package com.cramsan.hirsh.ui.screens.login

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.use
import com.cramsan.hirsh.ui.theme.HirshTheme
import kotlin.test.Test
import kotlin.test.assertEquals

/** Drives the login form with real key events, the way a hardware keyboard does. */
@OptIn(ExperimentalComposeUiApi::class, InternalComposeUiApi::class)
class LoginScreenKeyboardTest {

    private var submits = 0

    private fun withLogin(uiState: LoginUiState = LoginUiState(), block: ImageComposeScene.() -> Unit) {
        ImageComposeScene(width = 800, height = 600) {
            HirshTheme {
                LoginScreenContent(
                    uiState = uiState,
                    username = "drhirsh",
                    onUsernameChange = {},
                    password = "secret",
                    onPasswordChange = {},
                    onSubmit = { submits++ },
                )
            }
        }.use {
            it.render()
            it.block()
        }
    }

    private fun ImageComposeScene.press(key: Key) {
        sendKeyEvent(KeyEvent(key, KeyEventType.KeyDown))
        sendKeyEvent(KeyEvent(key, KeyEventType.KeyUp))
        render()
    }

    @Test
    fun `enter moves from username to password and then signs in`() = withLogin {
        press(Key.Tab)
        press(Key.Enter)
        assertEquals(0, submits)

        press(Key.Enter)
        assertEquals(1, submits)
    }

    @Test
    fun `enter does nothing while a sign in is running`() = withLogin(LoginUiState(isLoading = true)) {
        press(Key.Tab)
        press(Key.Enter)
        press(Key.Enter)
        assertEquals(0, submits)
    }
}
