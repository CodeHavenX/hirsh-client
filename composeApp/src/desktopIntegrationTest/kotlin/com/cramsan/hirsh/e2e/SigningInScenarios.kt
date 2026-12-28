package com.cramsan.hirsh.e2e

import com.cramsan.cmpbridge.driver.BridgeDriver
import com.cramsan.cmpbridge.find
import com.cramsan.hirsh.e2e.ScreenSize.PHONE
import com.cramsan.hirsh.e2e.ScreenSize.TABLET
import com.cramsan.hirsh.e2e.StaffRole.RESIDENT
import org.junit.Test
import java.awt.Color
import javax.imageio.ImageIO
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private const val REFUSED = "Usuario o contrasena incorrectos"
private const val PASSWORD_FIELD = "login_password_field"

/** Section 4.1 of `docs/user-journeys.md`, and what ends a session. */
abstract class SigningInScenarios(app: AppUnderTest) : LiveScenarios(app) {

    /** AUTH-2 */
    @Test
    fun aWrongPasswordIsRefusedAndCanBeCorrected() {
        val account = ServerFixtures.account(RESIDENT)
        driver.assertRefused(account.copy(password = "No-es-esta-1"))

        driver.type(PASSWORD_FIELD, account.password)
        driver.clickTag("login_submit_button")
        driver.waitUntilSignedIn()
    }

    /** AUTH-3 */
    @Test
    fun aDeactivatedAccountCannotSignIn() {
        val account = ServerFixtures.account(RESIDENT)
        ServerFixtures.deactivate(account)
        driver.assertRefused(account)
    }

    /** AUTH-4 */
    @Test
    fun enterInThePasswordSignsIn() {
        val account = ServerFixtures.account(RESIDENT)
        driver.type("login_username_field", account.username)
        driver.type(PASSWORD_FIELD, account.password)
        app.pressEnter()
        driver.waitUntilSignedIn()
        driver.assertSignedInAs(account)
    }

    /** AUTH-5 */
    @Test
    fun thePasswordCanBeShownAndHidden() {
        // Whether shown or not, screen readers and so the driver don't get to read it: wide letters take more ink than dots.
        driver.type(PASSWORD_FIELD, "WWWWWWWWWW")
        val hidden = driver.inkInPassword()
        driver.clickTag("login_show_password_button")
        driver.waitUntil { it.find("login_show_password_button")?.contentDescription == "Ocultar contrasena" }
        val shown = driver.inkInPassword()
        assertTrue(shown > 2 * hidden, "shown, it has $shown dark pixels, and $hidden before")

        driver.clickTag("login_show_password_button")
        driver.waitUntil { it.find("login_show_password_button")?.contentDescription == "Mostrar contrasena" }
        val hiddenAgain = driver.inkInPassword()
        assertTrue(shown > 2 * hiddenAgain, "hidden again, it has $hiddenAgain dark pixels, and $shown when shown")
    }

    /** How many dark pixels there are where the password's text goes, clear of the field's border and button. */
    private fun BridgeDriver.inkInPassword(): Int {
        val field = checkNotNull(getBounds(PASSWORD_FIELD))
        val screen = ImageIO.read(screenshot().inputStream())
        val columns = (field.x + 8).toInt()..(field.x + field.width * 0.75f).toInt()
        val rows = (field.y + field.height * 0.4f).toInt()..(field.y + field.height * 0.8f).toInt()
        return rows.sumOf { y -> columns.count { x -> Color(screen.getRGB(x, y)).run { red + green + blue } < 384 } }
    }

    /** AUTH-6, AUTH-7 */
    @Test
    fun theSessionIsKeptUntilSigningOut() {
        val account = ServerFixtures.account(RESIDENT)
        driver.login(account)
        app.reopen()
        driver.waitUntilSignedIn()
        driver.assertSignedInAs(account)

        driver.signOut()
        app.reopen()
        driver.waitForTag("login_username_field", timeoutMs = 30_000)
        assertFalse(driver.getHierarchy().containsTag("nav_profile"))
    }

    /** AUTH-9, AUTH-10 */
    @Test
    fun aPasswordIsChangedOnceTheCurrentOneIsRight() {
        val account = ServerFixtures.account(RESIDENT)
        val changed = account.copy(password = "Cambiada-${account.username}")
        driver.login(account)
        driver.clickTag("nav_profile")
        driver.type("profile_current_password_field", "No-es-esta-1")
        driver.type("profile_new_password_field", changed.password)
        driver.type("profile_confirm_password_field", changed.password)
        driver.clickTag("profile_update_password_button")
        driver.waitUntil { it.containsText("La contrasena actual no es correcta") }

        driver.type("profile_current_password_field", account.password)
        driver.clickTag("profile_update_password_button")
        driver.waitUntil { it.containsText("Contrasena actualizada.") }

        driver.signOut()
        driver.assertRefused(account)
        driver.login(changed)
    }

    /** AUTH-11 */
    @Test
    fun aTemporaryPasswordMustBeReplacedFirst() {
        val account = ServerFixtures.accountWithTemporaryPassword(RESIDENT)
        val chosen = account.copy(password = "Eleg1da-${account.username}")
        driver.loginWithTemporaryPassword(account)
        driver.waitUntil { it.containsText("Un administrador te dio una contrasena temporal") }
        assertFalse(driver.getHierarchy().isSignedIn(), "nothing else can be open yet")

        app.reopen()
        driver.waitUntil(timeoutMs = 30_000) { it.asksForNewPassword() }
        assertFalse(driver.getHierarchy().isSignedIn(), "reopening the app must not open anything else")

        driver.clickTag("new_password_sign_out_button")
        driver.waitForTag("login_username_field")
        driver.loginWithTemporaryPassword(account)

        driver.replaceTemporaryPassword(account.password, account.password)
        driver.waitUntil { it.containsText("Elige una contrasena distinta de la temporal") }
        driver.replaceTemporaryPassword("No-es-esta-1", chosen.password)
        driver.waitUntil { it.containsText("La contrasena temporal no es correcta") }

        driver.replaceTemporaryPassword(account.password, chosen.password)
        driver.waitUntilSignedIn()
        driver.waitForTag("patient_search_field")
        assertFalse(ServerFixtures.canSignIn(account.username, account.password), "the temporary password must end")

        driver.signOut()
        driver.login(chosen)
        driver.assertSignedInAs(chosen)
    }

    /** AUTH-11, when an administrator resets the password of someone who is using the app */
    @Test
    fun aResetPasswordMustBeReplacedInAnOpenSession() {
        val patient = ServerFixtures.patient()
        val account = ServerFixtures.account(RESIDENT)
        driver.login(account)
        driver.openRecord(patient)
        val reset = ServerFixtures.resetPassword(account)
        driver.clickTag("record_edit_button")
        driver.waitUntil(timeoutMs = 15_000) { it.asksForNewPassword() && !it.isSignedIn() }

        driver.replaceTemporaryPassword(reset.password, "Eleg1da-${account.username}")
        driver.waitUntilSignedIn()
        driver.openRecord(patient)
    }

    /** FAIL-3, while using the app */
    @Test
    fun aSessionThatExpiresLeadsToTheSignInPage() {
        val patient = ServerFixtures.patient()
        val account = ServerFixtures.account(RESIDENT)
        driver.login(account)
        driver.openRecord(patient)
        ServerFixtures.endSessions(account)
        driver.clickTag("record_edit_button")
        driver.waitForTag("login_username_field")
        driver.waitUntil { !it.containsTag("nav_profile") && !it.containsTag("nav_toggle_button") }

        driver.login(account)
        driver.openRecord(patient)
    }

    /** FAIL-3, while the app is closed */
    @Test
    fun aSessionThatExpiredBeforeOpeningTheAppLeadsToTheSignInPage() {
        val account = ServerFixtures.account(RESIDENT)
        driver.login(account)
        ServerFixtures.endSessions(account)
        app.reopen()
        driver.waitForTag("login_username_field", timeoutMs = 30_000)
        driver.login(account)
    }

    private fun BridgeDriver.assertRefused(account: StaffAccount) {
        type("login_username_field", account.username)
        type(PASSWORD_FIELD, account.password)
        clickTag("login_submit_button")
        waitUntil { it.containsText(REFUSED) }
        assertEquals(account.username, getHierarchy().find("login_username_field")?.text)
    }
}

/** Signs out from the profile, wherever the app is. */
fun BridgeDriver.signOut() {
    clickTag("nav_profile")
    clickTag("profile_sign_out_button")
    waitForTag("login_username_field")
}

/** Leaves the profile open. */
fun BridgeDriver.assertSignedInAs(account: StaffAccount) {
    clickTag("nav_profile")
    waitUntil { it.containsText(account.username) }
}

class DesktopSigningInTest : SigningInScenarios(DesktopApp())

class DesktopPhoneSigningInTest : SigningInScenarios(DesktopApp(PHONE))

class DesktopTabletSigningInTest : SigningInScenarios(DesktopApp(TABLET))

class WebSigningInTest : SigningInScenarios(WebApp())

class WebPhoneSigningInTest : SigningInScenarios(WebApp(PHONE))

class WebTabletSigningInTest : SigningInScenarios(WebApp(TABLET))
