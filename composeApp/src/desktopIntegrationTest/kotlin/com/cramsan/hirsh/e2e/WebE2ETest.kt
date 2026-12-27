package com.cramsan.hirsh.e2e

import com.cramsan.cmpbridge.driver.BridgeDriver
import com.cramsan.cmpbridge.driver.WebBridgeDriver
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.AfterClass
import org.junit.Before
import org.junit.BeforeClass
import java.io.File
import java.net.InetSocketAddress
import java.util.concurrent.Executors

/**
 * Runs [HissE2EScenarios] against the real Compose Web (wasmJs) app in a headless Chromium.
 * [WebBridgeDriver] reads Compose Web's own accessibility DOM, so unlike on desktop no in-app bridge
 * code is involved.
 *
 * The built app is served from [PORT], which is the origin the backend must be started with
 * (`CORS_ALLOWED_ORIGIN=http://localhost:3000`). A development server left running there makes
 * this fail to start; `-De2e.webPort` moves it, together with the backend's allowed origin.
 *
 * Every test gets its own browser, like [DesktopE2ETest]'s own process: a shared page would start
 * each test on whatever screen, or half-closed dialog, the previous one ended on.
 */
class WebE2ETest : HissE2EScenarios() {

    private lateinit var webDriver: WebBridgeDriver

    @Before
    fun openBrowser() = runBlocking {
        webDriver = WebBridgeDriver.connect("http://localhost:$PORT/")
    }

    @After
    fun closeBrowser() {
        if (::webDriver.isInitialized) webDriver.close()
    }

    override val driver: BridgeDriver get() = webDriver

    /** A browser counts pixels, not wheel notches. */
    override val wheelNotch = 100

    companion object {
        private val PORT = Integer.getInteger("e2e.webPort", 3000)
        private lateinit var server: HttpServer
        private val requests = Executors.newCachedThreadPool()

        @JvmStatic
        @BeforeClass
        fun serveWebApp() {
            val app = File(checkNotNull(System.getProperty("e2e.webApp")) { "Run through the desktopIntegrationTest task" })
            server = HttpServer.create(InetSocketAddress("localhost", PORT), 0).apply {
                executor = requests
                createContext("/") { exchange ->
                    val file = File(app, exchange.requestURI.path.trimStart('/').ifEmpty { "index.html" })
                    exchange.use {
                        if (!file.isFile) {
                            exchange.sendResponseHeaders(404, -1)
                        } else {
                            exchange.responseHeaders.add("Content-Type", contentType(file))
                            exchange.sendResponseHeaders(200, file.length())
                            file.inputStream().use { content -> content.copyTo(exchange.responseBody) }
                        }
                    }
                }
                start()
            }
        }

        @JvmStatic
        @AfterClass
        fun stopServing() {
            if (::server.isInitialized) server.stop(0)
            requests.shutdownNow()
        }

        // Browsers refuse to run a script or a wasm module served as anything else.
        private fun contentType(file: File): String = when (file.extension) {
            "html" -> "text/html"
            "js", "mjs" -> "text/javascript"
            "wasm" -> "application/wasm"
            "css" -> "text/css"
            else -> "application/octet-stream"
        }
    }
}
