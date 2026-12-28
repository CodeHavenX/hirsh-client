package com.cramsan.hirsh.ui.navigation

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.navigation.NavHostController
import androidx.navigation.compose.rememberNavController
import com.cramsan.hirsh.model.Permission
import com.cramsan.hirsh.model.Session
import com.cramsan.hirsh.repository.AuthRepository
import com.cramsan.hirsh.repository.InMemoryPatientRepository
import com.cramsan.hirsh.repository.PatientRepository
import com.cramsan.hirsh.repository.SessionRepository
import com.cramsan.hirsh.ui.screens.login.LoginViewModel
import com.cramsan.hirsh.ui.screens.newpassword.NewPasswordViewModel
import com.cramsan.hirsh.ui.screens.patientlist.PatientListViewModel
import com.cramsan.hirsh.ui.screens.profile.ProfileViewModel
import com.cramsan.hirsh.ui.theme.HirshTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test

/** An account on the server, whose password an administrator may have set. */
private class Server(var mustChangePassword: Boolean) : SessionRepository, AuthRepository {
    override val session = MutableStateFlow<Session?>(null)
    override val isRestoring = MutableStateFlow(true)

    private fun account() =
        Session("ana", "Ana Torres", permissions = setOf(Permission.PATIENT_READ.name), mustChangePassword = mustChangePassword)

    override suspend fun restore() {
        session.value = account()
        isRestoring.value = false
    }

    override suspend fun changePassword(currentPassword: String, newPassword: String) {
        mustChangePassword = false
    }

    override suspend fun login(username: String, password: String): Result<Session> =
        Result.success(account()).onSuccess { session.value = it }

    override suspend fun logout() {
        session.value = null
    }

    override fun forceLogout() = error("not used by this test")
    override suspend fun restoreSession(): Session? = error("not used by this test")
}

private const val PAGE = "new_password_update_password_button"
private const val PATIENT_LIST = "patient_search_field"

/** AUTH-11 of `docs/user-journeys.md`, without a server. */
@OptIn(ExperimentalTestApi::class, ExperimentalCoroutinesApi::class)
class TemporaryPasswordTest {

    private val server = Server(mustChangePassword = true)
    private lateinit var navController: NavHostController

    /** Unconfined, since navigation and the ViewModels insist on the main thread, which these tests don't run on. */
    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        startKoin {
            modules(
                module {
                    single<SessionRepository> { server }
                    single<AuthRepository> { server }
                    single<PatientRepository> { InMemoryPatientRepository() }
                    viewModelOf(::LoginViewModel)
                    viewModelOf(::NewPasswordViewModel)
                    viewModelOf(::PatientListViewModel)
                    viewModelOf(::ProfileViewModel)
                },
            )
        }
    }

    @AfterTest
    fun tearDown() {
        stopKoin()
        Dispatchers.resetMain()
    }

    private fun onTheApp(steps: ComposeUiTest.() -> Unit) = runDesktopComposeUiTest(width = 1280, height = 800) {
        setContent {
            navController = rememberNavController()
            HirshTheme { AppNavHost(server = "https://hiss.local", onChangeServer = null, navController = navController) }
        }
        steps()
    }

    private fun ComposeUiTest.waitForTag(tag: String) =
        waitUntil(timeoutMillis = 5_000) { onAllNodes(hasTestTag(tag)).fetchSemanticsNodes().isNotEmpty() }

    private fun ComposeUiTest.waitForOnly(tag: String, gone: String) {
        waitForTag(tag)
        waitUntil(timeoutMillis = 5_000) { onAllNodes(hasTestTag(gone)).fetchSemanticsNodes().isEmpty() }
    }

    private fun ComposeUiTest.changePassword() {
        onNodeWithTag("new_password_current_password_field").performTextInput("Temp0ral-2026")
        onNodeWithTag("new_password_new_password_field").performTextInput("Eleg1da-2026")
        onNodeWithTag("new_password_confirm_password_field").performTextInput("Eleg1da-2026")
        onNodeWithTag(PAGE).performScrollTo().performClick()
    }

    @Test
    fun `opening the app asks for a new password and then shows the home page`() = onTheApp {
        waitForOnly(PAGE, gone = "nav_profile")

        changePassword()

        waitForOnly(PATIENT_LIST, gone = PAGE)
    }

    @Test
    fun `a page opened directly leads to the new password`() = onTheApp {
        waitForTag(PAGE)
        listOf(Routes.PATIENTS, Routes.PROFILE, Routes.ACCOUNTS, Routes.patientRecord("1")).forEach { route ->
            runOnUiThread { navController.navigate(route) }
            waitForOnly(PAGE, gone = "nav_profile")
        }
    }

    @Test
    fun `signing out and in again asks again`() = onTheApp {
        waitForTag(PAGE)
        onNodeWithTag("new_password_sign_out_button").performScrollTo().performClick()
        waitForOnly("login_submit_button", gone = PAGE)

        onNodeWithTag("login_submit_button").performClick()

        waitForOnly(PAGE, gone = "login_submit_button")
    }

    @Test
    fun `a reset while the app is in use asks for a new password`() {
        server.mustChangePassword = false
        onTheApp {
            waitForTag(PATIENT_LIST)
            server.mustChangePassword = true
            runOnUiThread { server.session.value = server.session.value?.copy(mustChangePassword = true) }
            waitForOnly(PAGE, gone = "nav_profile")

            changePassword()

            waitForOnly(PATIENT_LIST, gone = PAGE)
        }
    }
}
