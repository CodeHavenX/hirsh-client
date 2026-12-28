package com.cramsan.hirsh.ui.screens.login

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cramsan.hirsh.repository.SessionRepository
import com.cramsan.hirsh.ui.components.LoadError
import com.cramsan.hirsh.ui.components.toLoadError
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class LoginUiState(
    val isLoading: Boolean = false,
    val loggedIn: Boolean = false,
    val error: String? = null,
)

internal const val LOGIN_ERROR = "No se pudo iniciar sesion. Intenta de nuevo."

class LoginViewModel(private val sessionRepository: SessionRepository) : ViewModel() {

    private val _uiState = MutableStateFlow(LoginUiState(loggedIn = sessionRepository.session.value != null))
    val uiState: StateFlow<LoginUiState> = _uiState.asStateFlow()

    fun login(username: String, password: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }
            sessionRepository.login(username, password)
                .onSuccess { _uiState.update { it.copy(isLoading = false, loggedIn = true) } }
                .onFailure { e -> _uiState.update { it.copy(isLoading = false, error = e.toLoginError()) } }
        }
    }
}

/** [SessionRepository.login] words a refusal itself; what else can go wrong has no message meant for people. */
private fun Throwable.toLoginError(): String? = when {
    this is IllegalArgumentException -> message
    toLoadError() == LoadError.UNREACHABLE -> LoadError.UNREACHABLE.message
    else -> LOGIN_ERROR
}
