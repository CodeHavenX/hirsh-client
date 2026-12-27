package com.cramsan.hirsh

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.use
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import com.cramsan.hirsh.di.initKoin
import com.cramsan.hirsh.network.ApiConfig
import com.cramsan.hirsh.network.ProbeResult
import com.cramsan.hirsh.network.ServerProbe
import com.cramsan.hirsh.repository.AuthRepository
import com.cramsan.hirsh.repository.ServerRepository
import com.cramsan.hirsh.repository.SessionRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.koin.core.context.stopKoin
import org.koin.mp.KoinPlatform
import java.io.File
import java.nio.file.Files
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** The app's real wiring, as installed on a new machine: no server, then one chosen while it runs. */
class FirstLaunchRealBackendTest {

    private val home = Files.createTempDirectory("hiss-first-launch")
    private val realHome = System.getProperty("user.home")

    @Before
    fun setUp() {
        System.setProperty("user.home", home.toString())
        System.setProperty("jpackage.app-path", "installed")
        initKoin()
    }

    @After
    fun tearDown() {
        stopKoin()
        System.setProperty("user.home", realHome)
        System.clearProperty("jpackage.app-path")
        home.toFile().deleteRecursively()
    }

    @Test
    fun aServerChosenOnFirstLaunchIsUsedWithoutARestart() = runBlocking {
        val koin = KoinPlatform.getKoin()
        val servers = koin.get<ServerRepository>()
        assumeTrue("The server is set for this machine", servers.server.value?.canChange != false)
        assertNull(servers.server.value)
        renderApp("first-launch")

        val found = koin.get<ServerProbe>().check(ApiConfig.BASE_URL)
        assumeTrue("No backend reachable at ${ApiConfig.BASE_URL}", found is ProbeResult.Found)
        servers.use((found as ProbeResult.Found).origin)

        // Signed out, as opposed to throwing: the request reached the server just chosen.
        assertNull(koin.get<AuthRepository>().restoreSession())
        assertEquals(ApiConfig.BASE_URL, home.resolve(".hiss").resolve("server-url.txt").toFile().readText())
        renderApp("server-chosen")
        assertEquals(false, koin.get<SessionRepository>().isRestoring.value)
    }

    /** Runs the UI on the real UI thread, which navigation insists on, until the app has settled. */
    private suspend fun renderApp(name: String) = withContext(Dispatchers.Main) {
        val owner = object : ViewModelStoreOwner {
            override val viewModelStore = ViewModelStore()
        }
        ImageComposeScene(width = 900, height = 700, coroutineContext = Dispatchers.Main) {
            CompositionLocalProvider(LocalViewModelStoreOwner provides owner) { App() }
        }.use { scene ->
            repeat(20) {
                scene.render(it * 16_000_000L)
                delay(50)
            }
            System.getenv("HISS_RENDER_DIR")?.let { directory ->
                File(directory, "$name.png").writeBytes(scene.render(400_000_000L).encodeToData()!!.bytes)
            }
        }
    }
}
