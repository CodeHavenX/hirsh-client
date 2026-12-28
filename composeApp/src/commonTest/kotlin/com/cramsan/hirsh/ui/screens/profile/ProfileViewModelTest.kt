package com.cramsan.hirsh.ui.screens.profile

import app.cash.turbine.test
import com.cramsan.hirsh.model.Session
import com.cramsan.hirsh.network.ApiError
import com.cramsan.hirsh.network.ApiException
import com.cramsan.hirsh.repository.AuthRepository
import com.cramsan.hirsh.repository.SessionRepository
import com.cramsan.hirsh.ui.forms.REQUIRED_TEXT
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

private val sampleSession = Session(username = "drpatel", displayName = "Dr. A. Patel", roles = listOf("PSYCHIATRIST"))

private class FakeSessionRepository(
    initialSession: Session? = null,
) : SessionRepository {
    private val _session = MutableStateFlow(initialSession)
    override val session: StateFlow<Session?> = _session.asStateFlow()
    override val isRestoring: StateFlow<Boolean> = MutableStateFlow(false).asStateFlow()

    var logoutCalls = 0
        private set

    override suspend fun login(username: String, password: String): Result<Session> =
        error("not used by ProfileViewModel")

    override suspend fun restore() = Unit

    override suspend fun logout() {
        logoutCalls++
        _session.value = null
    }

    override fun forceLogout() {
        _session.value = null
    }
}

private class FakeAuthRepository(var failure: Exception? = null) : AuthRepository {
    val changes = mutableListOf<Pair<String, String>>()

    override suspend fun changePassword(currentPassword: String, newPassword: String) {
        failure?.let { throw it }
        changes += currentPassword to newPassword
    }

    override suspend fun login(username: String, password: String): Result<Session> = error("not used by ProfileViewModel")
    override suspend fun restoreSession(): Session? = error("not used by ProfileViewModel")
    override suspend fun logout() = error("not used by ProfileViewModel")
}

@OptIn(ExperimentalCoroutinesApi::class)
class ProfileViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `signOut delegates to the session repository and clears the shared session`() = runTest(dispatcher) {
        val repository = FakeSessionRepository(initialSession = sampleSession)
        val viewModel = ProfileViewModel(repository, FakeAuthRepository())

        viewModel.signOut()
        dispatcher.scheduler.advanceUntilIdle()

        assertEquals(1, repository.logoutCalls)
        assertNull(repository.session.value)
    }

    @Test
    fun `uiState reflects the session repository's current session`() = runTest(dispatcher) {
        val viewModel = ProfileViewModel(FakeSessionRepository(initialSession = sampleSession), FakeAuthRepository())

        viewModel.uiState.test {
            awaitItem() // stateIn's synthetic initial value, before the real combine() emission
            assertEquals(sampleSession, awaitItem().session)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `submitting blocks with an error when a required field is blank`() = runTest(dispatcher) {
        val viewModel = ProfileViewModel(FakeSessionRepository(initialSession = sampleSession), FakeAuthRepository())
        viewModel.passwordForm.onCurrentPasswordChange("hunter2")
        viewModel.passwordForm.onNewPasswordChange("newpassword")

        viewModel.uiState.test {
            awaitItem()
            viewModel.passwordForm.submit()
            val state = awaitItem()
            assertEquals(mapOf(PasswordField.CONFIRM to REQUIRED_TEXT), state.password.fieldErrors.messages)
            assertEquals(false, state.password.updated)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `submitting blocks when newPassword is under 8 characters`() = runTest(dispatcher) {
        val viewModel = ProfileViewModel(FakeSessionRepository(initialSession = sampleSession), FakeAuthRepository())
        viewModel.passwordForm.onCurrentPasswordChange("hunter2")
        viewModel.passwordForm.onNewPasswordChange("short")
        viewModel.passwordForm.onConfirmPasswordChange("short")

        viewModel.uiState.test {
            awaitItem()
            viewModel.passwordForm.submit()
            val state = awaitItem()
            assertEquals("La nueva contrasena debe tener al menos 8 caracteres", state.password.fieldErrors[PasswordField.NEW])
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `submitting blocks when newPassword and confirmPassword do not match`() = runTest(dispatcher) {
        val viewModel = ProfileViewModel(FakeSessionRepository(initialSession = sampleSession), FakeAuthRepository())
        viewModel.passwordForm.onCurrentPasswordChange("hunter2")
        viewModel.passwordForm.onNewPasswordChange("newpassword")
        viewModel.passwordForm.onConfirmPasswordChange("different")

        viewModel.uiState.test {
            awaitItem()
            viewModel.passwordForm.submit()
            val state = awaitItem()
            assertEquals("Las contrasenas no coinciden", state.password.fieldErrors[PasswordField.CONFIRM])
            cancelAndIgnoreRemainingEvents()
        }
    }

    /** Submits a valid form against [auth], with a live collector so the resulting state can be read. */
    private fun TestScope.submitted(auth: FakeAuthRepository): ProfileViewModel {
        val viewModel = ProfileViewModel(FakeSessionRepository(initialSession = sampleSession), auth)
        backgroundScope.launch { viewModel.uiState.collect {} }
        viewModel.passwordForm.onCurrentPasswordChange("hunter2")
        viewModel.passwordForm.onNewPasswordChange("newpassword")
        viewModel.passwordForm.onConfirmPasswordChange("newpassword")
        viewModel.passwordForm.submit()
        return viewModel
    }

    @Test
    fun `submitting changes it on the backend, then clears the form and confirms`() = runTest(dispatcher) {
        val auth = FakeAuthRepository()
        val viewModel = submitted(auth)
        runCurrent()

        assertEquals(listOf("hunter2" to "newpassword"), auth.changes)
        assertEquals(ProfileUiState(session = sampleSession, password = PasswordFormState(updated = true)), viewModel.uiState.value)
    }

    @Test
    fun `submitting ignores a second call while one is in flight`() = runTest(dispatcher) {
        val auth = FakeAuthRepository()
        submitted(auth).passwordForm.submit()
        runCurrent()

        assertEquals(1, auth.changes.size)
    }

    @Test
    fun `a wrong current password is marked on its field and keeps what was typed`() = runTest(dispatcher) {
        val viewModel = submitted(FakeAuthRepository(ApiException(ApiError.Forbidden)))
        runCurrent()

        val state = viewModel.uiState.value
        assertEquals(mapOf(PasswordField.CURRENT to WRONG_PASSWORD_ERROR), state.password.fieldErrors.messages)
        assertNull(state.password.error)
        assertEquals("newpassword", state.password.newPassword)
        assertEquals(false, state.password.isSaving)
        assertEquals(false, state.password.updated)
    }

    @Test
    fun `any other failure shows a general message, never the confirmation`() = runTest(dispatcher) {
        val viewModel = submitted(FakeAuthRepository(IllegalStateException("offline")))
        runCurrent()

        assertEquals(PASSWORD_CHANGE_ERROR, viewModel.uiState.value.password.error)
        assertEquals(false, viewModel.uiState.value.password.updated)
    }
}
