package com.cramsan.hirsh.ui.navigation

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.navigation.NavHostController
import androidx.navigation.compose.rememberNavController
import androidx.navigationevent.DirectNavigationEventInput
import androidx.navigationevent.NavigationEventDispatcher
import androidx.navigationevent.NavigationEventDispatcherOwner
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import com.cramsan.hirsh.model.Account
import com.cramsan.hirsh.model.AccountProfile
import com.cramsan.hirsh.model.AccountRole
import com.cramsan.hirsh.model.Bed
import com.cramsan.hirsh.model.BedStatus
import com.cramsan.hirsh.model.ClinicalService
import com.cramsan.hirsh.model.NewAccount
import com.cramsan.hirsh.model.Permission
import com.cramsan.hirsh.model.ServiceDetails
import com.cramsan.hirsh.model.ServiceRef
import com.cramsan.hirsh.model.Session
import com.cramsan.hirsh.model.UserRef
import com.cramsan.hirsh.repository.AccountRepository
import com.cramsan.hirsh.repository.AdmissionCatalogRepository
import com.cramsan.hirsh.repository.EpisodeRepository
import com.cramsan.hirsh.repository.FacilityRepository
import com.cramsan.hirsh.repository.InMemoryEpisodeRepository
import com.cramsan.hirsh.repository.InMemoryPatientRepository
import com.cramsan.hirsh.repository.PatientRepository
import com.cramsan.hirsh.repository.ServiceBeds
import com.cramsan.hirsh.repository.SessionRepository
import com.cramsan.hirsh.ui.screens.accounts.AccountsViewModel
import com.cramsan.hirsh.ui.screens.admision.AdmisionViewModel
import com.cramsan.hirsh.ui.screens.patientlist.PatientListViewModel
import com.cramsan.hirsh.ui.screens.services.ServicesViewModel
import com.cramsan.hirsh.ui.theme.HirshTheme
import com.cramsan.hirsh.util.DefaultClock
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
import kotlin.test.assertEquals

private val SERVICE = ServiceRef("svc-psiq", "Psiquiatria")
private val PHYSICIAN = UserRef("usr-patel", "Anita Patel")

/** A server nobody has set up: tests fill it in as the administrator would on the page the form leads to. */
private class EmptyCatalog : AdmissionCatalogRepository {
    var services = emptyList<ServiceRef>()
    var physicians = emptyList<UserRef>()

    override suspend fun services() = services
    override suspend fun beds(serviceId: String) = ServiceBeds(available = emptyList(), total = 0)
    override suspend fun attendingPhysicians() = physicians
}

private class SignedInAdmin : SessionRepository {
    override val session = MutableStateFlow<Session?>(
        Session(
            "admin",
            "Admin",
            permissions = setOf(Permission.PATIENT_READ, Permission.EPISODE_WRITE, Permission.CATALOG_MANAGE, Permission.USER_MANAGE)
                .map { it.name }.toSet(),
        ),
    )
    override val isRestoring = MutableStateFlow(false)

    override suspend fun restore() = Unit
    override suspend fun login(username: String, password: String): Result<Session> = error("not used by this test")
    override suspend fun logout() = error("not used by this test")
    override fun forceLogout() = error("not used by this test")
}

private class NoServices : FacilityRepository {
    override val services = MutableStateFlow(emptyList<ClinicalService>())
    override val beds = MutableStateFlow(emptyMap<String, List<Bed>>())

    override suspend fun refresh() = Unit
    override suspend fun refreshBeds(serviceId: String) = Unit
    override suspend fun addService(code: String, details: ServiceDetails) = error("not used by this test")
    override suspend fun updateService(id: String, details: ServiceDetails) = error("not used by this test")
    override suspend fun setServiceActive(id: String, active: Boolean) = error("not used by this test")
    override suspend fun addBed(serviceId: String, number: String) = error("not used by this test")
    override suspend fun setBedStatus(serviceId: String, bedId: String, status: BedStatus) = error("not used by this test")
}

private class NoAccounts : AccountRepository {
    override val accounts = MutableStateFlow(emptyList<Account>())

    override suspend fun refresh() = Unit
    override suspend fun roles() = emptyList<AccountRole>()
    override suspend fun addAccount(account: NewAccount, temporaryPassword: String): Account = error("not used by this test")
    override suspend fun updateAccount(id: String, profile: AccountProfile) = error("not used by this test")
    override suspend fun resetPassword(id: String): String = error("not used by this test")
    override suspend fun deactivate(id: String) = error("not used by this test")
    override suspend fun reactivate(id: String) = error("not used by this test")
}

/** NAV-6 and NAV-7 of `docs/user-journeys.md`: the admission form's links that only show on a server not set up yet. */
@OptIn(ExperimentalTestApi::class, ExperimentalCoroutinesApi::class)
class AdmissionTripTest {

    private val catalog = EmptyCatalog()
    private val patients = InMemoryPatientRepository()
    private lateinit var navController: NavHostController

    /** Stands in for the Esc key and Android's back button, which only a real window listens to. */
    private val systemBack = DirectNavigationEventInput()
    private val backDispatcher = object : NavigationEventDispatcherOwner {
        override val navigationEventDispatcher = NavigationEventDispatcher().apply { addInput(systemBack) }
    }

    /** Unconfined, since navigation and the ViewModels insist on the main thread, which these tests don't run on. */
    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        startKoin {
            modules(
                module {
                    single<SessionRepository> { SignedInAdmin() }
                    single<PatientRepository> { patients }
                    single<EpisodeRepository> { InMemoryEpisodeRepository(DefaultClock()) }
                    single<AdmissionCatalogRepository> { catalog }
                    single<FacilityRepository> { NoServices() }
                    single<AccountRepository> { NoAccounts() }
                    viewModelOf(::PatientListViewModel)
                    viewModelOf(::AdmisionViewModel)
                    viewModelOf(::ServicesViewModel)
                    viewModelOf(::AccountsViewModel)
                },
            )
        }
    }

    @AfterTest
    fun tearDown() {
        stopKoin()
        Dispatchers.resetMain()
    }

    /** Opens an admission, over the patient list as in the app. */
    private fun onTheForm(steps: ComposeUiTest.() -> Unit) = runDesktopComposeUiTest(width = 1280, height = 800) {
        setContent {
            navController = rememberNavController()
            CompositionLocalProvider(LocalNavigationEventDispatcherOwner provides backDispatcher) {
                HirshTheme { AppNavHost(server = "https://hiss.local", onChangeServer = null, navController = navController) }
            }
        }
        waitForTag("patient_search_field")
        runOnUiThread { navController.navigate(Routes.admision(patients.patients.value.last().id)) }
        waitForTag("admision_motivo_field")
        steps()
    }

    private fun ComposeUiTest.waitForTag(tag: String) =
        waitUntil(timeoutMillis = 5_000) { onAllNodes(hasTestTag(tag)).fetchSemanticsNodes().isNotEmpty() }

    private fun ComposeUiTest.waitUntilGone(tag: String) =
        waitUntil(timeoutMillis = 5_000) { onAllNodes(hasTestTag(tag)).fetchSemanticsNodes().isEmpty() }

    private fun ComposeUiTest.click(tag: String) {
        waitForTag(tag)
        onNodeWithTag(tag).performClick()
    }

    private fun ComposeUiTest.typeReason() {
        onNodeWithTag("admision_motivo_field").performTextInput("Agitacion")
        waitForIdle()
    }

    private fun ComposeUiTest.assertReasonKept() {
        waitForTag("admision_motivo_field")
        onNodeWithTag("admision_motivo_field").assertTextContains("Agitacion")
    }

    @Test
    fun `services can be added in the middle of an admission`() = onTheForm {
        typeReason()
        click("admision_no_services_link")
        waitForTag("services_add_button")
        catalog.services = listOf(SERVICE)

        click("services_back_button")

        assertReasonKept()
        waitUntilGone("admision_no_services")

        // The form is still protected after the trip.
        runOnUiThread { systemBack.backCompleted() }
        waitForTag("leave_cancel_button")
    }

    @Test
    fun `accounts can be added in the middle of an admission, keeping the service`() {
        catalog.services = listOf(SERVICE)
        onTheForm {
            typeReason()
            click("admision_servicio_field")
            waitUntil { onAllNodes(hasText(SERVICE.name)).fetchSemanticsNodes().isNotEmpty() }
            onNodeWithText(SERVICE.name).performClick()
            click("admision_no_physicians_link")
            waitForTag("accounts_add_button")
            catalog.physicians = listOf(PHYSICIAN)

            click("accounts_back_button")

            assertReasonKept()
            onNodeWithText(SERVICE.name).assertIsDisplayed()
            waitUntilGone("admision_no_physicians")
        }
    }

    @Test
    fun `from the menu, services and accounts have nowhere to go back to`() = onTheForm {
        click("nav_services")
        waitForTag("services_add_button")
        onNodeWithTag("services_back_button").assertDoesNotExist()
        click("nav_accounts")
        waitForTag("accounts_add_button")
        onNodeWithTag("accounts_back_button").assertDoesNotExist()
    }

    @Test
    fun `leaving by the menu from the page the form led to asks for the form`() = onTheForm {
        typeReason()
        click("admision_no_services_link")
        waitForTag("services_add_button")

        click("nav_patients")
        click("leave_cancel_button")
        waitUntilGone("leave_cancel_button")
        assertEquals(Routes.SERVICES, navController.currentDestination?.route)

        click("nav_services")
        click("leave_confirm_button")
        waitUntilGone("services_back_button")
        waitForTag("services_add_button")

        // The form is gone, so there is nothing left to ask about.
        click("nav_patients")
        waitForTag("patient_search_field")
    }

    @Test
    fun `going back with Esc asks before closing a half-filled form, and closes an untouched one`() = onTheForm {
        typeReason()
        runOnUiThread { systemBack.backCompleted() }
        click("leave_cancel_button")
        waitUntilGone("leave_cancel_button")
        assertReasonKept()

        click("admision_cancel_button")
        click("leave_confirm_button")
        waitForTag("patient_search_field")

        runOnUiThread { navController.navigate(Routes.admision(patients.patients.value.last().id)) }
        waitForTag("admision_motivo_field")
        runOnUiThread { systemBack.backCompleted() }
        waitForTag("patient_search_field")
    }
}
