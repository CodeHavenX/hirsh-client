package com.cramsan.hirsh.ui.navigation

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.use
import com.cramsan.hirsh.model.Session
import com.cramsan.hirsh.repository.SessionRepository
import com.cramsan.hirsh.ui.press
import com.cramsan.hirsh.ui.theme.HirshTheme
import kotlinx.coroutines.flow.MutableStateFlow
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals

private class UnreachableSessionRepository : SessionRepository {
    override val session = MutableStateFlow<Session?>(null)
    override val isRestoring = MutableStateFlow(true)
    var attempts = 0

    override suspend fun restore() {
        attempts++
        throw IOException("connection refused")
    }

    override suspend fun login(username: String, password: String): Result<Session> = error("not used by this test")
    override suspend fun logout() = error("not used by this test")
    override fun forceLogout() = error("not used by this test")
}

class AppNavHostStartupTest {

    private val repository = UnreachableSessionRepository()
    private var changes = 0

    /** Launches against the unreachable server, then presses Enter on the [button]th button. */
    private fun launchAndPress(button: Int) {
        ImageComposeScene(width = 800, height = 800) {
            HirshTheme {
                AppNavHost(server = "https://hiss.local", onChangeServer = { changes++ }, sessionRepository = repository)
            }
        }.use { scene ->
            repeat(5) { scene.render(it * 16_000_000L) }
            assertEquals(1, repository.attempts)
            repeat(button) { scene.press(Key.Tab) }
            scene.press(Key.Enter)
            repeat(5) { scene.render((it + 5) * 16_000_000L) }
        }
    }

    @Test
    fun `an unreachable server at launch can be retried`() {
        launchAndPress(button = 1)

        assertEquals(2, repository.attempts)
        assertEquals(0, changes)
    }

    @Test
    fun `an unreachable server at launch can be changed`() {
        launchAndPress(button = 2)

        assertEquals(1, changes)
        assertEquals(1, repository.attempts)
    }
}
