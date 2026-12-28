package com.cramsan.hirsh.e2e

import com.cramsan.cmpbridge.driver.BridgeDriver
import com.cramsan.cmpbridge.driver.DesktopAppProcess
import com.cramsan.cmpbridge.driver.DesktopBridgeDriver
import com.cramsan.cmpbridge.driver.ManagedBridgeDriver
import com.cramsan.cmpbridge.driver.WebBridgeDriver
import com.microsoft.playwright.Dialog
import com.microsoft.playwright.Page
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.rules.TestRule
import org.junit.runners.model.Statement
import java.awt.Toolkit
import java.awt.datatransfer.DataFlavor
import java.io.File
import java.util.function.Consumer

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

    /** Closes the app and opens it again, as the same person on the same computer. Doesn't wait for a page to show. */
    fun reopen()

    /** Presses Enter in the field that was typed in last. */
    fun pressEnter()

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

/**
 * The real desktop app, in a process and a home directory of its own. On a [firstLaunch] it is as just
 * installed, and doesn't know its server yet.
 */
class DesktopApp(
    private val size: ScreenSize = ScreenSize.DESKTOP,
    private val firstLaunch: Boolean = false,
) : AppUnderTest {

    private var process: DesktopAppProcess? = null
    private var managedDriver: ManagedBridgeDriver? = null

    override val driver: BridgeDriver get() = checkNotNull(managedDriver) { "The app is not running" }

    private val temporaryFiles = File(System.getProperty("java.io.tmpdir"))

    /** Where the app keeps what it remembers between launches. */
    private var home: File? = null

    override fun start() {
        if (firstLaunch) File(temporaryFiles, LAUNCH_REQUEST).writeText("")
        launch()
        home = newestHome()
    }

    override fun reopen() {
        close()
        File(temporaryFiles, LAUNCH_REQUEST).writeText(checkNotNull(home).absolutePath)
        launch()
    }

    private fun launch() = runBlocking {
        val started = DesktopAppProcess.launch(mainClassFor(size))
        process = started
        managedDriver = ManagedBridgeDriver(started, DesktopBridgeDriver.connect(started.host, started.port))
        // The window opens at its usual size, wider than tall, and what is typed while it changes is lost.
        if (size != ScreenSize.DESKTOP) driver.waitUntil { it.height > it.width }
    }

    /**
     * Whether the app has ended by itself. Its process is no sign of that: on Linux it can hang after all of the app's
     * code is done, when libGLX's exit handler waits for an Xlib lock held by an AWT thread that no longer runs.
     */
    val hasExited: Boolean get() = homes().any { File(it, EXITED).exists() }

    /** What the window's own close button does. The driver only reaches what is inside the window, so `DesktopAppMain` does it. */
    fun closeWindow() = request(CLOSE_WINDOW_REQUEST)

    override fun pressEnter() {
        request(PRESS_ENTER_REQUEST)
        Thread.sleep(500)
    }

    private fun request(name: String) {
        File(newestHome(), name).createNewFile()
    }

    private fun newestHome() = checkNotNull(homes().maxByOrNull { it.lastModified() }) { "The app has no home directory" }

    private fun homes() = temporaryFiles.listFiles { file -> file.name.startsWith("cmp-bridge-e2e-home") }.orEmpty()

    override fun stop() {
        close()
        // cmp-bridge leaves the home it made for the app behind, which adds up to gigabytes over a full run.
        homes().forEach { it.deleteRecursively() }
        File(temporaryFiles, LAUNCH_REQUEST).delete()
    }

    private fun close() {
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

/** The ways of a browser to leave a page. */
enum class WayOut(val script: String) { RELOAD("location.reload()"), BACK("history.back()"), CLOSE("") }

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

    override fun reopen() {
        checkNotNull(webDriver).page.reload()
    }

    override fun pressEnter() {
        checkNotNull(webDriver).page.keyboard().press("Enter")
        Thread.sleep(500)
    }

    /** Tries to leave the page by [way], and says whether the browser asked first. It stays then, unless [thenLeave]. */
    fun asksBefore(way: WayOut, thenLeave: Boolean = false): Boolean {
        val page = checkNotNull(webDriver).page
        var asked = false
        val answer = Consumer<Dialog> { dialog ->
            asked = asked || dialog.type() == "beforeunload"
            if (thenLeave) dialog.accept() else dialog.dismiss()
        }
        page.onDialog(answer)
        try {
            if (way == WayOut.CLOSE) {
                // Not `page.close()`: on a page made by `browser.newPage()` it closes the whole context, without asking.
                page.context().newCDPSession(page).send("Page.close")
            } else {
                // Not `page.reload()` and the like, which wait for a new page that never comes.
                page.evaluate("() => { setTimeout(() => ${way.script}, 0) }")
            }
            page.waitForTimeout(1_500.0)
        } finally {
            page.offDialog(answer)
        }
        return asked
    }

    /** cmp-bridge keeps the page to itself. */
    private val WebBridgeDriver.page: Page
        get() = WebBridgeDriver::class.java.getDeclaredField("page").apply { isAccessible = true }.get(this) as Page

    /**
     * cmp-bridge can't choose the size yet (its issue 18), so this does it on the page itself.
     * Resizing moves what is on the page, and a click meanwhile lands where things used to be, so the app
     * is loaded again to start at its size.
     */
    private fun WebBridgeDriver.resize() {
        page.setViewportSize(size.width, size.height)
        page.reload()
        waitForTag("login_username_field", timeoutMs = 30_000)
    }
}
