package com.cramsan.hirsh.ui.screens.profile

import com.cramsan.hirsh.network.ApiError
import com.cramsan.hirsh.network.ApiException
import com.cramsan.hirsh.repository.AuthRepository
import com.cramsan.hirsh.ui.forms.FormErrors
import com.cramsan.hirsh.ui.forms.failedChecks
import com.cramsan.hirsh.ui.forms.requiredText
import com.cramsan.hirsh.ui.forms.toFieldErrors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** The fields of the password form, in screen order. */
enum class PasswordField { CURRENT, NEW, CONFIRM }

data class PasswordFormState(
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

private const val MIN_PASSWORD_LENGTH = 8

internal const val WRONG_PASSWORD_ERROR = "La contrasena actual no es correcta"
internal const val WRONG_TEMPORARY_PASSWORD_ERROR = "La contrasena temporal no es correcta"
internal const val SAME_PASSWORD_ERROR = "Elige una contrasena distinta de la temporal"
internal const val PASSWORD_CHANGE_ERROR = "No se pudo actualizar la contrasena"

/**
 * Changing one's own password, for the profile and for whoever has to replace a [temporary] one.
 * [onChanged] runs once the backend has the new password.
 */
class PasswordForm(
    private val authRepository: AuthRepository,
    private val scope: CoroutineScope,
    private val temporary: Boolean = false,
    private val onChanged: suspend () -> Unit = {},
) {
    private val _state = MutableStateFlow(PasswordFormState())
    val state: StateFlow<PasswordFormState> = _state.asStateFlow()

    fun onCurrentPasswordChange(value: String) =
        _state.update {
            it.copy(currentPassword = value, fieldErrors = it.fieldErrors.without(PasswordField.CURRENT), error = null, updated = false)
        }
    fun onNewPasswordChange(value: String) =
        _state.update {
            it.copy(newPassword = value, fieldErrors = it.fieldErrors.without(PasswordField.NEW, PasswordField.CONFIRM), error = null, updated = false)
        }
    fun onConfirmPasswordChange(value: String) =
        _state.update {
            it.copy(confirmPassword = value, fieldErrors = it.fieldErrors.without(PasswordField.CONFIRM), error = null, updated = false)
        }

    /** Changes the password on the backend, then clears the form and confirms it through [PasswordFormState.updated]. */
    fun submit() {
        val form = _state.value
        if (form.isSaving) return
        val failed = check(form)
        if (failed.isNotEmpty()) {
            _state.update { it.copy(fieldErrors = it.fieldErrors.refused(failed), error = null, updated = false) }
            return
        }
        _state.update { it.copy(isSaving = true, fieldErrors = FormErrors(), error = null, updated = false) }
        scope.launch {
            try {
                authRepository.changePassword(form.currentPassword, form.newPassword)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                showFailure(e)
                return@launch
            }
            _state.value = PasswordFormState(updated = true)
            onChanged()
        }
    }

    private fun check(form: PasswordFormState): Map<PasswordField, String> {
        val tooShort = form.newPassword.length < MIN_PASSWORD_LENGTH
        val unchanged = temporary && form.newPassword == form.currentPassword
        return failedChecks(
            PasswordField.CURRENT to requiredText(form.currentPassword),
            PasswordField.NEW to
                (
                    requiredText(form.newPassword)
                        ?: "La nueva contrasena debe tener al menos 8 caracteres".takeIf { tooShort }
                        ?: SAME_PASSWORD_ERROR.takeIf { unchanged }
                ),
            PasswordField.CONFIRM to
                (requiredText(form.confirmPassword) ?: "Las contrasenas no coinciden".takeIf { form.newPassword != form.confirmPassword }),
        )
    }

    private fun showFailure(failure: Exception) {
        val rejected = when (val error = (failure as? ApiException)?.error) {
            is ApiError.Forbidden ->
                mapOf(PasswordField.CURRENT to if (temporary) WRONG_TEMPORARY_PASSWORD_ERROR else WRONG_PASSWORD_ERROR)
            is ApiError.Validation -> error.toFieldErrors(BACKEND_FIELDS)
            else -> emptyMap()
        }
        _state.update {
            it.copy(
                isSaving = false,
                fieldErrors = it.fieldErrors.refused(rejected),
                error = PASSWORD_CHANGE_ERROR.takeIf { rejected.isEmpty() },
            )
        }
    }
}
