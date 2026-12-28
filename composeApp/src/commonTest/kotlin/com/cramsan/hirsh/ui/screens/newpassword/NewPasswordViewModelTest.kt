package com.cramsan.hirsh.ui.screens.newpassword

import com.cramsan.hirsh.model.Session
import com.cramsan.hirsh.network.ApiError
import com.cramsan.hirsh.network.ApiException
import com.cramsan.hirsh.repository.AuthRepository
import com.cramsan.hirsh.repository.SessionRepository
import com.cramsan.hirsh.ui.screens.profile.PASSWORD_CHANGE_ERROR
import com.cramsan.hirsh.ui.screens.profile.PasswordField
import com.cramsan.hirsh.ui.screens.profile.SAME_PASSWORD_ERROR
import com.cramsan.hirsh.ui.screens.profile.WRONG_TEMPORARY_PASSWORD_ERROR
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

private const val TEMPORARY = "Temp0ral-2026"
private const val CHOSEN = "Eleg1da-2026"
private val asked = Session("ana", "Ana Torres", mustChangePassword = true)

private class FakeAuthRepository(private val failure: Exception?) : AuthRepository {
    val changes = mutableListOf<Pair<String, String>>()

    override suspend fun changePassword(currentPassword: String, newPassword: String) {
        failure?.let { throw it }
        changes += currentPassword to newPassword
    }

    override suspend fun login(username: String, password: String): Result<Session> = error("not used by this test")
    override suspend fun restoreSession(): Session? = error("not used by this test")
    override suspend fun logout() = error("not used by this test")
}

/** [reachable] is whether the account can be read again. */
private class FakeSessionRepository(private val reachable: Boolean) : SessionRepository {
    override val session = MutableStateFlow<Session?>(asked)
    override val isRestoring = MutableStateFlow(false)

    override suspend fun restore() {
        if (!reachable) throw RuntimeException("Connection refused")
        session.value = asked.copy(mustChangePassword = false)
    }

    override suspend fun login(username: String, password: String): Result<Session> = error("not used by this test")
    override suspend fun logout() {
        session.value = null
    }

    override fun forceLogout() {
        session.value = null
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class NewPasswordViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun submitted(auth: FakeAuthRepository, sessions: FakeSessionRepository, newPassword: String = CHOSEN) =
        NewPasswordViewModel(sessions, auth).apply {
            passwordForm.onCurrentPasswordChange(TEMPORARY)
            passwordForm.onNewPasswordChange(newPassword)
            passwordForm.onConfirmPasswordChange(newPassword)
            passwordForm.submit()
        }

    @Test
    fun `a new password frees the session`() = runTest(dispatcher) {
        val auth = FakeAuthRepository(failure = null)
        val sessions = FakeSessionRepository(reachable = true)

        submitted(auth, sessions)
        runCurrent()

        assertEquals(listOf(TEMPORARY to CHOSEN), auth.changes)
        assertEquals(false, sessions.session.value?.mustChangePassword)
    }

    @Test
    fun `the temporary password is not accepted as the new one`() = runTest(dispatcher) {
        val auth = FakeAuthRepository(failure = null)
        val sessions = FakeSessionRepository(reachable = true)

        val viewModel = submitted(auth, sessions, newPassword = TEMPORARY)
        runCurrent()

        assertEquals(mapOf(PasswordField.NEW to SAME_PASSWORD_ERROR), viewModel.uiState.value.fieldErrors.messages)
        assertEquals(emptyList(), auth.changes)
        assertEquals(asked, sessions.session.value)
    }

    @Test
    fun `a wrong temporary password is marked on its field`() = runTest(dispatcher) {
        val sessions = FakeSessionRepository(reachable = true)

        val viewModel = submitted(FakeAuthRepository(ApiException(ApiError.Forbidden)), sessions)
        runCurrent()

        assertEquals(mapOf(PasswordField.CURRENT to WRONG_TEMPORARY_PASSWORD_ERROR), viewModel.uiState.value.fieldErrors.messages)
        assertEquals(asked, sessions.session.value)
    }

    @Test
    fun `any other failure shows a general message and stays`() = runTest(dispatcher) {
        val sessions = FakeSessionRepository(reachable = true)

        val viewModel = submitted(FakeAuthRepository(IllegalStateException("offline")), sessions)
        runCurrent()

        assertEquals(PASSWORD_CHANGE_ERROR, viewModel.uiState.value.error)
        assertEquals(asked, sessions.session.value)
    }

    @Test
    fun `when the account can't be read after the change, the user signs in again`() = runTest(dispatcher) {
        val auth = FakeAuthRepository(failure = null)
        val sessions = FakeSessionRepository(reachable = false)

        submitted(auth, sessions)
        runCurrent()

        assertEquals(1, auth.changes.size)
        assertNull(sessions.session.value)
    }

    @Test
    fun `signing out ends the session without a change`() = runTest(dispatcher) {
        val sessions = FakeSessionRepository(reachable = true)

        NewPasswordViewModel(sessions, FakeAuthRepository(failure = null)).signOut()
        runCurrent()

        assertNull(sessions.session.value)
    }
}
