package com.cramsan.hirsh.repository

import com.cramsan.hirsh.model.Permission
import com.cramsan.hirsh.model.Session
import com.cramsan.hirsh.model.canSign
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

private val unlicensed = Session("dr", "Dr. Reyes", permissions = setOf(Permission.DOCUMENT_SIGN.name))
private val licensed = unlicensed.copy(medicalLicense = "CMP-45821")

/** [onServer] is what the next read of the account returns; null fails it. */
private class FakeSessionRepository(initial: Session?, private val onServer: Session?) : SessionRepository {
    var reads = 0
    override val session = MutableStateFlow(initial)
    override val isRestoring = MutableStateFlow(false)
    override suspend fun restore() {
        reads++
        session.value = onServer ?: throw RuntimeException("Connection refused")
    }
    override suspend fun login(username: String, password: String): Result<Session> = error("not used by this test")
    override suspend fun logout() = error("not used by this test")
    override fun forceLogout() = error("not used by this test")
}

class RefreshMissingLicenseTest {

    @Test
    fun `a license added after signing in is picked up`() = runTest {
        val sessions = FakeSessionRepository(unlicensed, onServer = licensed)

        sessions.refreshMissingLicense()

        assertEquals(true, sessions.session.value?.canSign)
    }

    @Test
    fun `without a connection the session stays as it was`() = runTest {
        val sessions = FakeSessionRepository(unlicensed, onServer = null)

        sessions.refreshMissingLicense()

        assertEquals(unlicensed, sessions.session.value)
    }

    @Test
    fun `nothing is read again for those who can sign or whose role doesn't`() = runTest {
        listOf(licensed, Session("res", "Residente"), null).forEach { session ->
            val sessions = FakeSessionRepository(session, onServer = licensed)
            sessions.refreshMissingLicense()
            assertEquals(0, sessions.reads)
        }
    }
}
