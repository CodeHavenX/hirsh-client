package com.cramsan.hirsh.e2e

import com.cramsan.cmpbridge.driver.BridgeDriver
import com.cramsan.cmpbridge.find
import com.cramsan.hirsh.TEST_SERVER
import com.cramsan.hirsh.e2e.ScreenSize.PHONE
import com.cramsan.hirsh.e2e.ScreenSize.TABLET
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

private const val ADDRESS_FIELD = "server_address_field"
private const val START_TIMEOUT_MS = 30_000L

// Section 4.2 of `docs/user-journeys.md`. Only the installed app asks for its server: the web app is told
// by the page it is served in, and offers no way to change it.

/** SERVER-1 to SERVER-3: the app just installed, which knows of no server. */
abstract class FirstLaunchScenarios(size: ScreenSize) : LiveScenarios(DesktopApp(size, firstLaunch = true)) {

    /** SERVER-1 */
    @Test
    fun theFirstLaunchAsksForTheServerAndRemembersIt() {
        driver.waitForTag(ADDRESS_FIELD, START_TIMEOUT_MS)
        assertFalse(driver.getHierarchy().containsTag("server_cancel_button"), "there is no server to go back to")
        driver.connectTo(ServerConnection.ADDRESS.substringAfter("://"))
        driver.loginAsAdmin()

        app.reopen()
        driver.waitUntilSignedIn()
    }

    /** SERVER-2 */
    @Test
    fun anAddressWithoutAHissServerIsExplained() {
        WebAppServer.start()
        driver.assertRefused("hospital central", "Escribe la direccion del servidor, por ejemplo")
        // Nothing listens on port 1.
        driver.assertRefused("localhost:1", "No se pudo conectar. Revisa la direccion")
        driver.assertRefused(WebAppServer.ORIGIN, "Hay un servidor en esa direccion, pero no es el de HISS")

        driver.connectTo(ServerConnection.ADDRESS)
        driver.waitForTag("login_username_field")
    }

    /** SERVER-3 */
    @Test
    fun anUnencryptedServerIsOnlyUsedOnceAccepted() {
        // This machine under a name the app doesn't know to be this machine.
        val address = ServerConnection.ADDRESS.replace("localhost", "127.1")
        driver.connectTo(address)
        driver.waitForTag("server_unencrypted_warning")
        app.reopen()

        driver.waitForTag(ADDRESS_FIELD, START_TIMEOUT_MS)
        driver.connectTo(address)
        driver.clickTag("server_accept_unencrypted_button")
        driver.loginAsAdmin()
    }

    private fun BridgeDriver.assertRefused(address: String, explanation: String) {
        connectTo(address)
        waitUntil(timeoutMs = 15_000) { it.containsText(explanation) }
        assertEquals(address, getHierarchy().find(ADDRESS_FIELD)?.text)
    }
}

/** SERVER-4 and the half of SERVER-5 that only the installed app has. */
abstract class ServerChangeScenarios(size: ScreenSize) : LiveScenarios(DesktopApp(size)) {

    /** SERVER-4 */
    @Test
    fun theServerIsChangedFromTheSignInPage() {
        driver.openAdvancedOptions(server = ServerConnection.ADDRESS)
        driver.clickTag("login_change_server_button")
        driver.waitForTag(ADDRESS_FIELD)
        assertEquals(ServerConnection.ADDRESS, driver.getHierarchy().find(ADDRESS_FIELD)?.text)
        driver.type(ADDRESS_FIELD, TEST_SERVER)
        driver.clickTag("server_cancel_button")
        driver.openAdvancedOptions(server = ServerConnection.ADDRESS)

        driver.clickTag("login_change_server_button")
        driver.connectTo(TEST_SERVER)
        driver.openAdvancedOptions(server = TEST_SERVER)
        // The old one is gone, so only the new one can answer.
        ServerConnection.cut()
        driver.loginAsAdmin()
        app.reopen()
        driver.waitUntilSignedIn()
    }

    /** SERVER-5 */
    @Test
    fun aServerThatIsGoneAtLaunchCanBeChanged() {
        ServerConnection.cut()
        app.reopen()
        driver.clickTag("connection_change_server_button", START_TIMEOUT_MS)
        driver.waitForTag(ADDRESS_FIELD)
        driver.clickTag("server_cancel_button")
        driver.clickTag("connection_change_server_button", START_TIMEOUT_MS)
        driver.connectTo(TEST_SERVER)
        driver.loginAsAdmin()
    }

    private fun BridgeDriver.openAdvancedOptions(server: String) {
        waitForTag("login_advanced_options_button")
        assertFalse(getHierarchy().containsTag("login_change_server_button"), "they start folded")
        clickTag("login_advanced_options_button")
        waitForTag("login_change_server_button")
        waitUntilStill("login_change_server_button")
        waitUntil { it.containsText("Servidor: $server") }
    }
}

/** What doesn't take choosing the server, so it happens in a browser too. */
abstract class ServerDownScenarios(app: AppUnderTest) : LiveScenarios(app) {

    /** SERVER-5. Also that only the installed app offers to change the server. */
    @Test
    fun aServerThatIsDownAtLaunchCanBeRetried() {
        ServerConnection.cut()
        app.reopen()
        driver.waitForTag("connection_failed", START_TIMEOUT_MS)
        assertEquals(app is DesktopApp, driver.getHierarchy().containsTag("connection_change_server_button"))
        driver.clickTag("connection_retry_button")
        driver.waitForTag("connection_retry_button")

        ServerConnection.connect()
        driver.clickTag("connection_retry_button")
        driver.waitForTag("login_username_field")
        assertEquals(app is DesktopApp, driver.getHierarchy().containsTag("login_advanced_options_button"))
        driver.loginAsAdmin()
    }

    /** SERVER-6 */
    @Test
    fun signingInWithoutAConnectionIsExplained() {
        val account = ServerFixtures.account(StaffRole.RESIDENT)
        ServerConnection.cut()
        driver.type("login_username_field", account.username)
        driver.type("login_password_field", account.password)
        driver.clickTag("login_submit_button")
        driver.waitUntil(timeoutMs = 15_000) { it.containsText("No se pudo conectar con el servidor") }

        ServerConnection.connect()
        driver.clickTag("login_submit_button")
        driver.waitUntilSignedIn()
    }
}

private fun BridgeDriver.connectTo(address: String) {
    type(ADDRESS_FIELD, address, timeoutMs = START_TIMEOUT_MS)
    clickTag("server_connect_button")
}

class DesktopFirstLaunchTest : FirstLaunchScenarios(ScreenSize.DESKTOP)

class DesktopPhoneFirstLaunchTest : FirstLaunchScenarios(PHONE)

class DesktopTabletFirstLaunchTest : FirstLaunchScenarios(TABLET)

class DesktopServerChangeTest : ServerChangeScenarios(ScreenSize.DESKTOP)

class DesktopPhoneServerChangeTest : ServerChangeScenarios(PHONE)

class DesktopTabletServerChangeTest : ServerChangeScenarios(TABLET)

class DesktopServerDownTest : ServerDownScenarios(DesktopApp())

class DesktopPhoneServerDownTest : ServerDownScenarios(DesktopApp(PHONE))

class DesktopTabletServerDownTest : ServerDownScenarios(DesktopApp(TABLET))

class WebServerDownTest : ServerDownScenarios(WebApp())

class WebPhoneServerDownTest : ServerDownScenarios(WebApp(PHONE))

class WebTabletServerDownTest : ServerDownScenarios(WebApp(TABLET))
