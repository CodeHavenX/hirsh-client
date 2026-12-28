package com.cramsan.hirsh.e2e

import com.cramsan.cmpbridge.driver.BridgeDriver
import com.cramsan.cmpbridge.driver.DesktopAppProcess
import com.cramsan.cmpbridge.driver.DesktopBridgeDriver
import com.cramsan.cmpbridge.driver.ManagedBridgeDriver
import com.cramsan.cmpbridge.driver.WebBridgeDriver
import com.microsoft.playwright.Page
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.rules.TestRule
import org.junit.runners.model.Statement
import java.awt.Toolkit
import java.awt.datatransfer.DataFlavor
import java.io.File

/** The sizes the app must work at: those of the `PreviewResponsive` screenshots. */
enum class ScreenSize(val width: Int, val height: Int) {
    PHONE(400, 800),
    TABLET(820, 1024),
    DESKTOP(1280, 800),
}

/** The app on one platform and at one size, started anew for each test and always signed out. */
interface AppUnderTest {
    val driver: BridgeDriver

    fun start()

    fun stop()

    /** The text on the clipboard the app writes to, or null where this JVM can't read it. */
    fun clipboardText(): String? = null

    /** The bytes of a file the app saved at [location], or null where this JVM can't reach it. */
    fun savedFile(location: String): ByteArray? = null
}

/** What every group of scenarios builds on: a freshly started app per test, on either platform. */
abstract class LiveScenarios(protected val app: AppUnderTest) {

    protected val driver: BridgeDriver get() = app.driver

    /** Runs the app around each test, and saves what was on screen when one fails. */
    @get:Rule
    val runningApp = TestRule { test, description ->
        object : Statement() {
            override fun evaluate() {
                ServerConnection.connect()
                try {
                    app.start()
                    test.evaluate()
                } catch (e: Throwable) {
                    try {
                        val directory = File(System.getProperty("e2e.failures")).apply { mkdirs() }
                        File(directory, "${description.testClass.simpleName}.${description.methodName}.png").writeBytes(driver.screenshot())
                    } catch (noScreenshot: Exception) {
                        e.addSuppressed(noScreenshot)
                    }
                    throw e
                } finally {
                    app.stop()
                }
            }
        }
    }

    protected fun BridgeDriver.scrollUntilVisible(tag: String, containerTag: String) =
        scrollUntilVisible(tag, containerTag, step = scrollStep)

    /** Answers every question of the open PHQ-9: 16 points, or 17 and the suicide alert with [suicidalThoughts]. */
    protected fun answerPhq9(suicidalThoughts: Boolean) {
        (1..9).forEach { item ->
            val answer = if (item < 9) 2 else if (suicidalThoughts) 1 else 0
            val tag = "scale_option_q${item}_$answer"
            driver.scrollUntilVisible(tag, "screen_scroll_container")
            driver.clickTag(tag)
        }
    }

    protected fun savedPdfLocation(): String {
        driver.waitForTag("pdf_download_saved", timeoutMs = 60_000)
        return checkNotNull(driver.getHierarchy().firstTextMatching { it.startsWith(PDF_SAVED) }).removePrefix(PDF_SAVED)
    }

    private companion object {
        const val PDF_SAVED = "PDF guardado: "
    }
}

/** The real desktop app, in a process and a home directory of its own. */
class DesktopApp(private val size: ScreenSize = ScreenSize.DESKTOP) : AppUnderTest {

    private var process: DesktopAppProcess? = null
    private var managedDriver: ManagedBridgeDriver? = null

    override val driver: BridgeDriver get() = checkNotNull(managedDriver) { "The app is not running" }

    override fun start() = runBlocking {
        val started = DesktopAppProcess.launch(mainClassFor(size))
        process = started
        managedDriver = ManagedBridgeDriver(started, DesktopBridgeDriver.connect(started.host, started.port))
        // The window opens at its usual size, wider than tall, and what is typed while it changes is lost.
        if (size != ScreenSize.DESKTOP) driver.waitUntil { it.height > it.width }
    }

    override fun stop() {
        // Connecting can fail after the process has started, leaving no driver to close it.
        managedDriver?.close() ?: process?.close()
        managedDriver = null
        process = null
    }

    /** The app and this JVM share the system clipboard. */
    override fun clipboardText(): String? =
        Toolkit.getDefaultToolkit().systemClipboard.getData(DataFlavor.stringFlavor) as String

    override fun savedFile(location: String): ByteArray? = File(location).readBytes()
}

/** The built web app in a headless Chromium. Its accessibility tree is all the driver reads. */
class WebApp(private val size: ScreenSize = ScreenSize.DESKTOP) : AppUnderTest {

    private var webDriver: WebBridgeDriver? = null

    override val driver: BridgeDriver get() = checkNotNull(webDriver) { "The app is not running" }

    override fun start() = runBlocking {
        val connected = WebBridgeDriver.connect(WebAppServer.start())
        webDriver = connected
        connected.resize()
    }

    override fun stop() {
        webDriver?.close()
        webDriver = null
    }

    /** cmp-bridge can't resize yet (its issue 18), so this reaches for the page it keeps to itself. */
    private fun WebBridgeDriver.resize() {
        val page = WebBridgeDriver::class.java.getDeclaredField("page").apply { isAccessible = true }.get(this) as Page
        // Until the page has been laid out again, a click would land where things used to be. The login
        // form is centered, so it moves at every size: they all differ in height from the browser's own.
        val before = waitForTag(FIRST_FIELD, timeoutMs = 30_000)
        check(page.viewportSize().height != size.height) { "The browser already has this height, so nothing would move" }
        page.setViewportSize(size.width, size.height)
        waitUntil { getBounds(FIRST_FIELD).let { it != null && it.y != before.y } }
    }

    private companion object {
        const val FIRST_FIELD = "login_username_field"
    }
}
