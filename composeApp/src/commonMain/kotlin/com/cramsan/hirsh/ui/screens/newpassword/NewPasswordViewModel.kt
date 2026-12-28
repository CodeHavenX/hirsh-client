package com.cramsan.hirsh.ui.screens.newpassword

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cramsan.hirsh.repository.AuthRepository
import com.cramsan.hirsh.repository.SessionRepository
import com.cramsan.hirsh.ui.screens.profile.PasswordForm
import com.cramsan.hirsh.ui.screens.profile.PasswordFormState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** Replaces the temporary password of the signed-in user. */
class NewPasswordViewModel(
    private val sessionRepository: SessionRepository,
    authRepository: AuthRepository,
) : ViewModel() {

    val passwordForm = PasswordForm(authRepository, viewModelScope, temporary = true, onChanged = ::continueSession)

    val uiState: StateFlow<PasswordFormState> = passwordForm.state

    /** Reads the account again, which now opens the rest of the app. */
    private suspend fun continueSession() {
        try {
            sessionRepository.restore()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // The password did change, so this page has nothing left to offer: signing in again does.
            sessionRepository.forceLogout()
        }
    }

    fun signOut() {
        viewModelScope.launch {
            sessionRepository.logout()
        }
    }
}
