package com.cramsan.hirsh.repository

import com.cramsan.hirsh.model.Session
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

private val open = Session("ana", "Ana Torres")
private val asked = open.copy(mustChangePassword = true)

/** Reading the account again finds its password reset, unless not [reachable]. */
private class ResettableSessionRepository(initial: Session?, private val reachable: Boolean = true) : SessionRepository {
    var reads = 0
    override val session = MutableStateFlow(initial)
    override val isRestoring = MutableStateFlow(false)
    override suspend fun restore() {
        reads++
        if (!reachable) throw RuntimeException("Connection refused")
        session.value = asked
    }
    override suspend fun login(username: String, password: String): Result<Session> = error("not used by this test")
    override suspend fun logout() = error("not used by this test")
    override fun forceLogout() = error("not used by this test")
}

class RefreshAfterPasswordResetTest {

    @Test
    fun `an open session learns that the password was reset`() = runTest {
        val sessions = ResettableSessionRepository(open)

        sessions.refreshAfterPasswordReset()

        assertEquals(asked, sessions.session.value)
    }

    @Test
    fun `without a connection the session stays as it was`() = runTest {
        val sessions = ResettableSessionRepository(open, reachable = false)

        sessions.refreshAfterPasswordReset()

        assertEquals(open, sessions.session.value)
    }

    @Test
    fun `nothing is read again when it is known or nobody is signed in`() = runTest {
        listOf(asked, null).forEach { session ->
            val sessions = ResettableSessionRepository(session)
            sessions.refreshAfterPasswordReset()
            assertEquals(0, sessions.reads)
        }
    }
}
