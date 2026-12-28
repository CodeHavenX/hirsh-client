package com.cramsan.hirsh.ui.screens.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cramsan.hirsh.model.Session
import com.cramsan.hirsh.repository.AuthRepository
import com.cramsan.hirsh.repository.SessionRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ProfileUiState(
    val session: Session? = null,
    val password: PasswordFormState = PasswordFormState(),
)

class ProfileViewModel(
    private val sessionRepository: SessionRepository,
    authRepository: AuthRepository,
) : ViewModel() {

    /** The session stays open after a change. */
    val passwordForm = PasswordForm(authRepository, viewModelScope)

    val uiState: StateFlow<ProfileUiState> = combine(sessionRepository.session, passwordForm.state, ::ProfileUiState)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ProfileUiState())

    fun signOut() {
        viewModelScope.launch {
            sessionRepository.logout()
        }
    }
}
