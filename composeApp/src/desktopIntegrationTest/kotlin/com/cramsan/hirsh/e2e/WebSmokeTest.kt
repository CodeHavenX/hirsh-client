package com.cramsan.hirsh.e2e

import com.cramsan.hirsh.TEST_SERVER
import com.microsoft.playwright.Browser
import com.microsoft.playwright.BrowserType
import com.microsoft.playwright.Keyboard
import com.microsoft.playwright.Locator
import com.microsoft.playwright.Page
import com.microsoft.playwright.Playwright
import com.microsoft.playwright.Route
import com.microsoft.playwright.options.BoundingBox
import com.microsoft.playwright.options.WaitForSelectorState
import org.junit.AfterClass
import org.junit.Assume.assumeTrue
import org.junit.BeforeClass
import org.junit.Test
import java.io.IOException
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.file.Path
import kotlin.random.Random
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

private const val START_TIMEOUT_MS = 60_000.0
private const val STEP_TIMEOUT_MS = 15_000.0
private const val SETTLE_MS = 150.0
private const val MAX_SCROLLS = 50

private val WRITES = setOf("POST", "PUT", "PATCH", "DELETE")

/** Still faster than a person. With no delay at all, fields drop letters. */
private const val KEY_DELAY_MS = 50.0

/**
 * The web app in a real browser, for what only goes wrong there: which cookies a page can read, how
 * a failed connection is reported, and what the backend allows another origin to do. The screens
 * themselves are covered on desktop.
 *
 * Compose draws on a canvas, but keeps an invisible element per node for screen readers, whose id is
 * the node's `testTag`. Those say where to click -- except once a menu inside a dialog has closed:
 * Compose then keeps listing the menu, until the page is reloaded.
 *
 * No server is needed for the page: the browser is
 * handed the built files directly, so a dev server running on the same port doesn't matter.
 */
class WebSmokeTest {

    private val username: String? = System.getenv("HIRSH_ADMIN_USERNAME")
    private val password: String? = System.getenv("HIRSH_ADMIN_PASSWORD")

    @Test
    fun savesChangesFromABrowser() {
        requireBackend()
        val code = "WEB-${Random.nextInt(100_000, 999_999)}"
        inBrowser("saves-changes") {
            navigate(WebAppServer.ORIGIN)
            typeInto("login_username_field", username!!, START_TIMEOUT_MS)
            typeInto("login_password_field", password!!)
            clickTag("login_submit_button")

            clickTag("nav_services")
            clickTag("services_add_button")
            typeInto("service_name_field", "Servicio $code")
            typeInto("service_code_field", code)
            val confirmButton = await("service_confirm_button")
            clickTag("service_type_field")
            clickTag("service_type_field_option_0")
            waitForTimeout(SETTLE_MS)
            assertSaves { clickOn(confirmButton) }

            // Only what the backend saved survives this, the session included.
            reload()
            clickTag("nav_services", START_TIMEOUT_MS)
            clickTag("service_deactivate_$code")
            assertSaves { clickTag("service_deactivate_confirm_button") }

            reload()
            clickTag("nav_services", START_TIMEOUT_MS)
            await("service_reactivate_$code")
        }
    }

    @Test
    fun saysSoWhenTheServerCannotBeReached() = inBrowser("unreachable") {
        route("${ServerConnection.ADDRESS}/**") { it.abort() }
        navigate(WebAppServer.ORIGIN)
        await("connection_failed", START_TIMEOUT_MS)
    }

    private fun requireBackend() {
        val request = HttpRequest.newBuilder(URI("$TEST_SERVER/api/v1/auth/me")).header("Origin", WebAppServer.ORIGIN).build()
        val status = try {
            HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.discarding()).statusCode()
        } catch (e: IOException) {
            null
        }
        assumeTrue("No backend reachable at $TEST_SERVER", status != null)
        assumeTrue("HIRSH_ADMIN_USERNAME/HIRSH_ADMIN_PASSWORD are not set", username != null && password != null)
        // Failing, not skipping: in CI a skipped test would go unnoticed.
        assertNotEquals(403, status, "Start the backend with CORS_ALLOWED_ORIGIN=${WebAppServer.ORIGIN}")
    }

    /** Runs [steps] in a fresh browser session, and fails if the app crashed at any point. */
    private fun inBrowser(name: String, steps: Page.() -> Unit) {
        ServerConnection.connect()
        browser.newContext().use { context ->
            // Chromium can't tell that a page it was handed directly is local, and by default keeps
            // other pages from calling this machine.
            context.grantPermissions(listOf("local-network-access"))
            val page = context.newPage()
            val crashes = mutableListOf<String>()
            val console = mutableListOf<String>()
            page.onPageError { crashes += it }
            page.onConsoleMessage { console += it.text() }
            page.setDefaultTimeout(STEP_TIMEOUT_MS)
            page.route("${WebAppServer.ORIGIN}/**", ::serveWebApp)
            try {
                page.steps()
                assertEquals(emptyList(), crashes, "the app crashed")
            } catch (e: Throwable) {
                page.screenshot(Page.ScreenshotOptions().setPath(Path.of(System.getProperty("e2e.webReports"), "$name.png")))
                println((console + crashes).joinToString("\n", prefix = "Browser console:\n"))
                throw e
            }
        }
    }

    private fun serveWebApp(route: Route) {
        val path = URI(route.request().url()).path
        val content = WebAppServer.file(path)
        if (content == null) {
            route.fulfill(Route.FulfillOptions().setStatus(404))
        } else {
            route.fulfill(Route.FulfillOptions().setBodyBytes(content).setContentType(WebAppServer.contentType(path)))
        }
    }

    /** [action] must send a change to the backend, which must accept it. */
    private fun Page.assertSaves(action: () -> Unit) {
        val response = waitForResponse({ it.url().startsWith(ServerConnection.ADDRESS) && it.request().method() in WRITES }, action)
        assertTrue(response.ok(), "${response.request().method()} ${response.url()} answered ${response.status()}")
    }

    /** Waits for the element tagged [tag] to be shown and stop moving, and says where it is. */
    private fun Page.await(tag: String, timeoutMs: Double = STEP_TIMEOUT_MS): BoundingBox {
        val element = locator("[id='$tag']")
        element.waitFor(
            Locator.WaitForOptions().setState(WaitForSelectorState.VISIBLE).setTimeout(timeoutMs),
        )
        var box = element.boundingBox()
        while (true) {
            waitForTimeout(SETTLE_MS)
            val next = element.boundingBox()
            if (next.x == box.x && next.y == box.y && next.height == box.height) return next
            box = next
        }
    }

    // Not `click` and `type`: Page's own, which take a selector, would win over these.
    private fun Page.clickTag(tag: String, timeoutMs: Double = STEP_TIMEOUT_MS) {
        var box = await(tag, timeoutMs)
        val height = viewportSize().height
        // Other tests add services too, so the one this test added can be further down the list.
        repeat(MAX_SCROLLS) {
            if (box.y + box.height <= height) return@repeat
            mouse().move(viewportSize().width / 2.0, height / 2.0)
            mouse().wheel(0.0, height / 2.0)
            box = await(tag, timeoutMs)
        }
        assertTrue(box.y + box.height <= height, "$tag could not be scrolled into view")
        clickOn(box)
    }

    private fun Page.typeInto(tag: String, text: String, timeoutMs: Double = STEP_TIMEOUT_MS) {
        clickTag(tag, timeoutMs)
        waitForTimeout(SETTLE_MS)
        keyboard().type(text, Keyboard.TypeOptions().setDelay(KEY_DELAY_MS))
    }

    private fun Page.clickOn(box: BoundingBox) = mouse().click(box.x + box.width / 2, box.y + box.height / 2)

    companion object {
        private lateinit var playwright: Playwright
        private lateinit var browser: Browser

        @JvmStatic
        @BeforeClass
        fun launchBrowser() {
            playwright = Playwright.create()
            // Compose needs WebGL, which CI machines can only do in software.
            browser = playwright.chromium().launch(BrowserType.LaunchOptions().setArgs(listOf("--enable-unsafe-swiftshader")))
        }

        @JvmStatic
        @AfterClass
        fun closeBrowser() {
            if (::playwright.isInitialized) playwright.close()
        }
    }
}
