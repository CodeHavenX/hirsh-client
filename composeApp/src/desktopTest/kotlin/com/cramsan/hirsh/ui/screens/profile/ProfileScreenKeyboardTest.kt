package com.cramsan.hirsh.ui.screens.profile

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.use
import com.cramsan.hirsh.ui.press
import com.cramsan.hirsh.ui.theme.HirshTheme
import kotlin.test.Test
import kotlin.test.assertEquals

class ProfileScreenKeyboardTest {

    @Test
    fun `enter moves through the password fields and then updates`() {
        var updates = 0
        ImageComposeScene(width = 800, height = 800) {
            HirshTheme {
                ProfileScreenContent(
                    uiState = ProfileUiState(),
                    onCurrentPasswordChange = {},
                    onNewPasswordChange = {},
                    onConfirmPasswordChange = {},
                    onUpdatePassword = { updates++ },
                    onSignOut = {},
                )
            }
        }.use { scene ->
            scene.render()
            scene.press(Key.Tab)
            scene.press(Key.Enter)
            scene.press(Key.Enter)
            assertEquals(0, updates)

            scene.press(Key.Enter)
            assertEquals(1, updates)
        }
    }
}
