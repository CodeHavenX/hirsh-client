package com.cramsan.hirsh.ui.screens.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cramsan.hirsh.model.Session
import com.cramsan.hirsh.repository.SessionRepository
import com.cramsan.hirsh.ui.forms.FormErrors
import com.cramsan.hirsh.ui.forms.failedChecks
import com.cramsan.hirsh.ui.forms.requiredText
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** The fields of the password form, in screen order. */
enum class PasswordField { CURRENT, NEW, CONFIRM }

data class ProfileUiState(
    val session: Session? = null,
    val currentPassword: String = "",
    val newPassword: String = "",
    val confirmPassword: String = "",
    val fieldErrors: FormErrors<PasswordField> = FormErrors(),
    val updated: Boolean = false,
)

private data class PasswordForm(
    val currentPassword: String = "",
    val newPassword: String = "",
    val confirmPassword: String = "",
    val fieldErrors: FormErrors<PasswordField> = FormErrors(),
    val updated: Boolean = false,
)

class ProfileViewModel(private val sessionRepository: SessionRepository) : ViewModel() {

    private val formState = MutableStateFlow(PasswordForm())

    val uiState: StateFlow<ProfileUiState> = combine(sessionRepository.session, formState) { session, form ->
        ProfileUiState(
            session = session,
            currentPassword = form.currentPassword,
            newPassword = form.newPassword,
            confirmPassword = form.confirmPassword,
            fieldErrors = form.fieldErrors,
            updated = form.updated,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ProfileUiState())

    fun onCurrentPasswordChange(value: String) =
        formState.update {
            it.copy(currentPassword = value, fieldErrors = it.fieldErrors.without(PasswordField.CURRENT), updated = false)
        }
    fun onNewPasswordChange(value: String) =
        formState.update {
            it.copy(newPassword = value, fieldErrors = it.fieldErrors.without(PasswordField.NEW, PasswordField.CONFIRM), updated = false)
        }
    fun onConfirmPasswordChange(value: String) =
        formState.update {
            it.copy(confirmPassword = value, fieldErrors = it.fieldErrors.without(PasswordField.CONFIRM), updated = false)
        }

    /**
     * No backend to persist against yet -- validates, then clears the form and
     * flips [ProfileUiState.updated] as a local confirmation. Never calls
     * [SessionRepository] or any repository; there's nothing to write through.
     */
    fun updatePassword() {
        val form = formState.value
        val tooShort = form.newPassword.length < MIN_PASSWORD_LENGTH
        val failed = failedChecks(
            PasswordField.CURRENT to requiredText(form.currentPassword),
            PasswordField.NEW to
                (requiredText(form.newPassword) ?: "La nueva contrasena debe tener al menos 8 caracteres".takeIf { tooShort }),
            PasswordField.CONFIRM to
                (requiredText(form.confirmPassword) ?: "Las contrasenas no coinciden".takeIf { form.newPassword != form.confirmPassword }),
        )
        if (failed.isNotEmpty()) {
            formState.update { it.copy(fieldErrors = it.fieldErrors.refused(failed), updated = false) }
            return
        }
        formState.update { PasswordForm(updated = true) }
    }

    fun signOut() {
        viewModelScope.launch {
            sessionRepository.logout()
        }
    }

    private companion object {
        const val MIN_PASSWORD_LENGTH = 8
    }
}
