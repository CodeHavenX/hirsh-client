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

    /** Launches against the unreachable server, then moves on by each of [tabs] and presses Enter there. */
    private fun launchAndPress(vararg tabs: Int) {
        ImageComposeScene(width = 800, height = 800) {
            HirshTheme {
                AppNavHost(server = "https://hiss.local", onChangeServer = { changes++ }, sessionRepository = repository)
            }
        }.use { scene ->
            repeat(5) { scene.render(it * 16_000_000L) }
            assertEquals(1, repository.attempts)
            var frame = 5
            for (count in tabs) {
                repeat(count) { scene.press(Key.Tab) }
                scene.press(Key.Enter)
                // Long enough for the advanced options to unfold.
                repeat(60) { scene.render(frame++ * 16_000_000L) }
            }
        }
    }

    @Test
    fun `an unreachable server at launch can be retried`() {
        launchAndPress(1)

        assertEquals(2, repository.attempts)
        assertEquals(0, changes)
    }

    @Test
    fun `an unreachable server at launch can be changed from the advanced options`() {
        launchAndPress(2, 1)

        assertEquals(1, changes)
        assertEquals(1, repository.attempts)
    }
}
