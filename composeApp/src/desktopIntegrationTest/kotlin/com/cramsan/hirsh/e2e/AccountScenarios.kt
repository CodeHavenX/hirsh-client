package com.cramsan.hirsh.e2e

import com.cramsan.cmpbridge.driver.BridgeDriver
import com.cramsan.cmpbridge.find
import com.cramsan.hirsh.e2e.ScreenSize.PHONE
import com.cramsan.hirsh.e2e.ScreenSize.TABLET
import org.junit.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Section 4.9 of `docs/user-journeys.md`. */
abstract class AccountScenarios(app: AppUnderTest) : LiveScenarios(app) {

    /** ACC-2, ACC-6 */
    @Test
    fun theTemporaryPasswordsThatAreShownSignIn() {
        val number = uniqueNumber()
        val username = "e2e$number"
        driver.loginAsAdmin()
        driver.fillNewAccount(username, documentNumber = number)
        val first = StaffAccount(id = "", username, driver.shownIn("account_add_temp_password_field"))
        driver.clickTag("account_add_confirm_button")
        driver.waitUntil { !it.containsTag("account_add_confirm_button") }
        driver.signOut()
        val chosen = driver.enterWith(first)
        driver.assertSignedInAs(chosen)

        driver.signOut()
        driver.loginAsAdmin()
        driver.clickTag("nav_accounts")
        driver.clickTag("account_reset_$username", timeoutMs = 60_000)
        driver.clickTag("account_reset_confirm_button")
        val reset = first.copy(password = driver.shownIn("account_reset_password_field"))
        driver.clickTag("account_reset_confirm_button")
        driver.waitUntil { !it.containsTag("account_reset_confirm_button") }
        assertFalse(ServerFixtures.canSignIn(username, chosen.password), "a reset must end the old password")
        driver.signOut()
        driver.assertSignedInAs(driver.enterWith(reset))
    }

    /**
     * Signs in with the temporary password of [account] and replaces it where the server asks to, which
     * is AUTH-11's matter. Returns the account with the password it has then.
     */
    private fun BridgeDriver.enterWith(account: StaffAccount): StaffAccount {
        submitLogin(account.username, account.password) { it.isSignedIn() || it.asksForNewPassword() }
        waitUntil(timeoutMs = 15_000) { it.isSignedIn() || it.asksForNewPassword() }
        if (getHierarchy().isSignedIn()) return account
        val chosen = account.copy(password = "Eleg1da-${account.password}")
        replaceTemporaryPassword(account.password, chosen.password)
        waitUntilSignedIn()
        return chosen
    }

    /** ACC-3 */
    @Test
    fun anAccountThatCannotBeCreatedIsExplained() {
        val taken = ServerFixtures.account(StaffRole.RESIDENT)
        driver.loginAsAdmin()
        driver.clickTag("nav_accounts")
        driver.clickTag("accounts_add_button")
        driver.clickTag("account_add_confirm_button")
        driver.waitForTag("form_error_summary")
        assertTrue(driver.getHierarchy().containsTag("account_add_first_name_field"), "the form must stay open")
        driver.clickTag("account_add_cancel_button")
        driver.waitUntil { !it.containsTag("account_add_cancel_button") }

        val number = uniqueNumber()
        driver.fillNewAccount(taken.username, documentNumber = number)
        driver.clickTag("account_add_confirm_button")
        driver.waitUntil { it.containsText("Ya existe una cuenta con ese usuario") }

        driver.type("account_add_username_field", "e2e$number")
        driver.clickTag("account_add_confirm_button")
        driver.waitUntil { !it.containsTag("account_add_confirm_button") }
        driver.waitForTag("account_row_e2e$number", timeoutMs = 60_000)
    }

    private fun BridgeDriver.shownIn(field: String): String {
        waitForTag(field)
        return checkNotNull(getHierarchy().find(field)?.text)
    }

    /** Eight digits, as a national identity document has. */
    private fun uniqueNumber() = System.nanoTime().toString().takeLast(8)
}

class DesktopAccountsTest : AccountScenarios(DesktopApp())

class DesktopPhoneAccountsTest : AccountScenarios(DesktopApp(PHONE))

class DesktopTabletAccountsTest : AccountScenarios(DesktopApp(TABLET))

class WebAccountsTest : AccountScenarios(WebApp())

class WebPhoneAccountsTest : AccountScenarios(WebApp(PHONE))

class WebTabletAccountsTest : AccountScenarios(WebApp(TABLET))
