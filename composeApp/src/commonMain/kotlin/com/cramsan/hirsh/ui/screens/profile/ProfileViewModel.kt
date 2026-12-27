package com.cramsan.hirsh.ui.screens.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cramsan.hirsh.model.Session
import com.cramsan.hirsh.network.ApiError
import com.cramsan.hirsh.network.ApiException
import com.cramsan.hirsh.repository.AuthRepository
import com.cramsan.hirsh.repository.SessionRepository
import com.cramsan.hirsh.ui.forms.FormErrors
import com.cramsan.hirsh.ui.forms.failedChecks
import com.cramsan.hirsh.ui.forms.requiredText
import com.cramsan.hirsh.ui.forms.toFieldErrors
import kotlinx.coroutines.CancellationException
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
    val error: String? = null,
    val isSaving: Boolean = false,
    val updated: Boolean = false,
)

private data class PasswordForm(
    val currentPassword: String = "",
    val newPassword: String = "",
    val confirmPassword: String = "",
    val fieldErrors: FormErrors<PasswordField> = FormErrors(),
    val error: String? = null,
    val isSaving: Boolean = false,
    val updated: Boolean = false,
)

/** `PasswordChangeRequest`'s names for this form's fields. */
private val BACKEND_FIELDS = mapOf(
    "currentPassword" to PasswordField.CURRENT,
    "newPassword" to PasswordField.NEW,
)

internal const val WRONG_PASSWORD_ERROR = "La contrasena actual no es correcta"
internal const val PASSWORD_CHANGE_ERROR = "No se pudo actualizar la contrasena"

class ProfileViewModel(
    private val sessionRepository: SessionRepository,
    private val authRepository: AuthRepository,
) : ViewModel() {

    private val formState = MutableStateFlow(PasswordForm())

    val uiState: StateFlow<ProfileUiState> = combine(sessionRepository.session, formState) { session, form ->
        ProfileUiState(
            session = session,
            currentPassword = form.currentPassword,
            newPassword = form.newPassword,
            confirmPassword = form.confirmPassword,
            fieldErrors = form.fieldErrors,
            error = form.error,
            isSaving = form.isSaving,
            updated = form.updated,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ProfileUiState())

    fun onCurrentPasswordChange(value: String) =
        formState.update {
            it.copy(currentPassword = value, fieldErrors = it.fieldErrors.without(PasswordField.CURRENT), error = null, updated = false)
        }
    fun onNewPasswordChange(value: String) =
        formState.update {
            it.copy(newPassword = value, fieldErrors = it.fieldErrors.without(PasswordField.NEW, PasswordField.CONFIRM), error = null, updated = false)
        }
    fun onConfirmPasswordChange(value: String) =
        formState.update {
            it.copy(confirmPassword = value, fieldErrors = it.fieldErrors.without(PasswordField.CONFIRM), error = null, updated = false)
        }

    /**
     * Changes the password on the backend, then clears the form and confirms it through
     * [ProfileUiState.updated]. The session stays open.
     */
    fun updatePassword() {
        val form = formState.value
        if (form.isSaving) return
        val tooShort = form.newPassword.length < MIN_PASSWORD_LENGTH
        val failed = failedChecks(
            PasswordField.CURRENT to requiredText(form.currentPassword),
            PasswordField.NEW to
                (requiredText(form.newPassword) ?: "La nueva contrasena debe tener al menos 8 caracteres".takeIf { tooShort }),
            PasswordField.CONFIRM to
                (requiredText(form.confirmPassword) ?: "Las contrasenas no coinciden".takeIf { form.newPassword != form.confirmPassword }),
        )
        if (failed.isNotEmpty()) {
            formState.update { it.copy(fieldErrors = it.fieldErrors.refused(failed), error = null, updated = false) }
            return
        }
        formState.update { it.copy(isSaving = true, fieldErrors = FormErrors(), error = null, updated = false) }
        viewModelScope.launch {
            try {
                authRepository.changePassword(form.currentPassword, form.newPassword)
                formState.value = PasswordForm(updated = true)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val rejected = when (val error = (e as? ApiException)?.error) {
                    is ApiError.Forbidden -> mapOf(PasswordField.CURRENT to WRONG_PASSWORD_ERROR)
                    is ApiError.Validation -> error.toFieldErrors(BACKEND_FIELDS)
                    else -> emptyMap()
                }
                formState.update {
                    it.copy(
                        isSaving = false,
                        fieldErrors = it.fieldErrors.refused(rejected),
                        error = PASSWORD_CHANGE_ERROR.takeIf { rejected.isEmpty() },
                    )
                }
            }
        }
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
