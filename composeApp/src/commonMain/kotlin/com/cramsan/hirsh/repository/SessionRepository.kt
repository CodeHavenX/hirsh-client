package com.cramsan.hirsh.repository

import com.cramsan.hirsh.model.Session
import com.cramsan.hirsh.model.needsLicenseToSign
import com.cramsan.hirsh.network.SessionCookies
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The one place in the app that can answer "who's logged in, and what's
 * their role?" past the login screen -- shared by [com.cramsan.hirsh.ui.screens.login.LoginViewModel],
 * [com.cramsan.hirsh.ui.screens.profile.ProfileViewModel], and
 * [com.cramsan.hirsh.ui.navigation.AppNavHost] so a login/logout made through
 * any one of them is immediately visible to the others.
 *
 * Deliberately a separate interface from [AuthRepository] rather than an
 * extension of it -- adding a `session` property directly onto
 * `AuthRepository` would break every existing `AuthRepository` fake across
 * this repo's tests, the same way HISS-112 breaks `PatientRepository`'s.
 */
interface SessionRepository {
    val session: StateFlow<Session?>

    /**
     * True until [restore] has resolved once. [com.cramsan.hirsh.ui.navigation.AppNavHost] holds
     * off choosing a start destination until this flips to `false`, so a cold start doesn't
     * flash the login screen before a still-valid session has had a chance to restore (HISS-611).
     */
    val isRestoring: StateFlow<Boolean>

    suspend fun login(username: String, password: String): Result<Session>
    suspend fun logout()

    /**
     * Calls [AuthRepository.restoreSession] once and publishes the result -- a network
     * round-trip (`GET /api/v1/auth/me`), so it can't run synchronously in the constructor.
     * [com.cramsan.hirsh.ui.navigation.AppNavHost] calls it on launch, and
     * [refreshMissingLicense] and [refreshAfterPasswordReset] to read the account again.
     */
    suspend fun restore()

    /**
     * Clears local session state only, without calling through to [AuthRepository.logout] --
     * for when the *server* already considers the session dead (a 401), so there's no point
     * making a network call of our own to tell it something it just told us.
     */
    fun forceLogout()
}

/**
 * Reads the account again if it can't sign for lack of a CMP number, since an administrator may
 * have added it after this session started. Without an answer, the session stays as it was.
 */
suspend fun SessionRepository.refreshMissingLicense() {
    if (session.value?.needsLicenseToSign != true) return
    try {
        restore()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        // The page that asked reports its own connection problems.
    }
}

/**
 * Reads the account again after the server refused a request because the password is temporary: an
 * administrator reset it while this session was open. Without an answer, the next refusal tries again.
 */
suspend fun SessionRepository.refreshAfterPasswordReset() {
    if (session.value?.mustChangePassword != false) return
    try {
        restore()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        // Whoever made the refused request reports its failure.
    }
}

/**
 * Wraps [AuthRepository] and holds nothing persistent itself: the session is the backend's
 * cookie, which the `HttpClient`'s own storage saves between launches ([sessionCookies]), so the
 * app keeps no separate record of who was signed in (HISS-664).
 */
class DefaultSessionRepository(
    private val authRepository: AuthRepository,
    private val sessionCookies: SessionCookies,
) : SessionRepository {

    private val _session = MutableStateFlow<Session?>(null)
    override val session: StateFlow<Session?> = _session.asStateFlow()

    private val _isRestoring = MutableStateFlow(true)
    override val isRestoring: StateFlow<Boolean> = _isRestoring.asStateFlow()

    override suspend fun login(username: String, password: String): Result<Session> =
        authRepository.login(username, password).onSuccess { _session.value = it }

    override suspend fun restore() {
        _session.value = authRepository.restoreSession()
        _isRestoring.value = false
    }

    override suspend fun logout() {
        try {
            authRepository.logout()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Best-effort: the local intent to sign out wins even if the network call to tell
            // the server failed outright (not just "already had no session," which
            // KtorAuthRepository already treats as success) -- otherwise a network failure here
            // would both leave the session stuck non-null and, worse, crash the caller (this is
            // usually reached from a plain `viewModelScope.launch { }` with no catch of its own,
            // e.g. ProfileViewModel.signOut()).
        }
        // After the call above, which needs the cookie -- and even when it failed, or the next
        // launch would restore the session the user just signed out of.
        sessionCookies.clear()
        _session.value = null
    }

    override fun forceLogout() {
        _session.value = null
    }
}
