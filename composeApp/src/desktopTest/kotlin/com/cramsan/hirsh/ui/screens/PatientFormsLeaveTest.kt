package com.cramsan.hirsh.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.navigationevent.DirectNavigationEventInput
import androidx.navigationevent.NavigationEventDispatcher
import androidx.navigationevent.NavigationEventDispatcherOwner
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import com.cramsan.hirsh.repository.InMemoryPatientRepository
import com.cramsan.hirsh.ui.forms.LeaveGuard
import com.cramsan.hirsh.ui.screens.patientedit.EditPatientScreen
import com.cramsan.hirsh.ui.screens.patientedit.EditPatientViewModel
import com.cramsan.hirsh.ui.screens.patientregister.RegisterPatientScreen
import com.cramsan.hirsh.ui.screens.patientregister.RegisterPatientViewModel
import com.cramsan.hirsh.ui.theme.HirshTheme
import com.cramsan.hirsh.util.DefaultClock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** What the live tests can't do to a half-filled patient form: press Esc, or Android's back button. */
@OptIn(ExperimentalTestApi::class, ExperimentalCoroutinesApi::class)
class PatientFormsLeaveTest {

    private val patients = InMemoryPatientRepository()
    private var closed = 0

    private val systemBack = DirectNavigationEventInput()
    private val backDispatcher = object : NavigationEventDispatcherOwner {
        override val navigationEventDispatcher = NavigationEventDispatcher().apply { addInput(systemBack) }
    }

    @BeforeTest
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private fun showing(form: @Composable () -> Unit, steps: ComposeUiTest.() -> Unit) =
        runDesktopComposeUiTest(width = 1280, height = 1600) {
            setContent {
                CompositionLocalProvider(LocalNavigationEventDispatcherOwner provides backDispatcher) { HirshTheme { form() } }
            }
            steps()
        }

    private fun ComposeUiTest.pressEsc() {
        waitForIdle()
        runOnUiThread { systemBack.backCompleted() }
        waitForIdle()
    }

    private fun ComposeUiTest.assertEscAsks(field: String) {
        pressEsc()
        onNodeWithTag("leave_confirm_button").assertDoesNotExist()

        onNodeWithTag(field).performScrollTo().performTextInput("9")
        pressEsc()
        onNodeWithTag("leave_cancel_button").performClick()
        assertEquals(0, closed)

        pressEsc()
        onNodeWithTag("leave_confirm_button").performClick()
        waitForIdle()
        assertEquals(1, closed)
    }

    @Test
    fun `going back from a registration with Esc asks once something is typed`() {
        val viewModel = RegisterPatientViewModel(patients, DefaultClock())
        val guard = LeaveGuard()
        showing({
            RegisterPatientScreen(
                onRegistered = {}, onCancel = { closed++ }, onViewExistingPatient = {}, leaveGuard = guard, viewModel = viewModel,
            )
        }) { assertEscAsks("register_phone_field") }
    }

    @Test
    fun `going back from an edit with Esc asks once something is changed`() {
        val viewModel = EditPatientViewModel(patients)
        val guard = LeaveGuard()
        showing({
            EditPatientScreen(patients.patients.value.first().id, onSaved = {}, onCancel = { closed++ }, leaveGuard = guard, viewModel = viewModel)
        }) { assertEscAsks("edit_phone_field") }
    }
}
