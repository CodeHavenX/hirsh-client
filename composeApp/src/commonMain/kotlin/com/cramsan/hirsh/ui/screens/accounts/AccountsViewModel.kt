package com.cramsan.hirsh.ui.screens.accounts

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cramsan.hirsh.model.Account
import com.cramsan.hirsh.model.AccountDocumentType
import com.cramsan.hirsh.model.AccountProfile
import com.cramsan.hirsh.model.AccountRole
import com.cramsan.hirsh.model.NewAccount
import com.cramsan.hirsh.network.ApiError
import com.cramsan.hirsh.network.ApiException
import com.cramsan.hirsh.repository.AccountRepository
import com.cramsan.hirsh.ui.forms.FormErrors
import com.cramsan.hirsh.ui.forms.dni
import com.cramsan.hirsh.ui.forms.email
import com.cramsan.hirsh.ui.forms.failedChecks
import com.cramsan.hirsh.ui.forms.maxLength
import com.cramsan.hirsh.ui.forms.phone
import com.cramsan.hirsh.ui.forms.requiredChoice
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
import kotlin.random.Random

/** The create dialog's fields; see [NewAccount] for what they become. */
data class AddAccountForm(
    val firstName: String = "",
    val lastName: String = "",
    val secondLastName: String = "",
    val username: String = "",
    val documentType: AccountDocumentType = AccountDocumentType.NID,
    val documentNumber: String = "",
    val role: AccountRole? = null,
    val profile: AccountProfile = AccountProfile(),
)

/** The fields of the account dialogs that can be invalid, in screen order, and how to read each from the form. */
enum class AccountField(internal val value: (AddAccountForm) -> Any?) {
    FIRST_NAME({ it.firstName }),
    LAST_NAME({ it.lastName }),
    SECOND_LAST_NAME({ it.secondLastName }),
    USERNAME({ it.username }),

    /** What makes a number valid depends on the kind of document. */
    DOCUMENT_NUMBER({ it.documentType to it.documentNumber }),
    ROLE({ it.role }),
    EMAIL({ it.profile.email }),
    PHONE({ it.profile.phone }),
    MEDICAL_LICENSE({ it.profile.medicalLicense }),
    SPECIALIST_REGISTRY({ it.profile.specialistRegistry }),
}

sealed class AccountDialog {
    data object None : AccountDialog()
    data class Add(
        val form: AddAccountForm = AddAccountForm(),
        val tempPassword: String,
        val error: String? = null,
        val fieldErrors: FormErrors<AccountField> = FormErrors(),
        val isSaving: Boolean = false,
    ) : AccountDialog()

    /** Only [profile] is editable: the API can't rename an account or change its username (HISS-653). */
    data class Edit(
        val account: Account,
        val profile: AccountProfile = account.profile,
        val error: String? = null,
        val fieldErrors: FormErrors<AccountField> = FormErrors(),
        val isSaving: Boolean = false,
    ) : AccountDialog()

    /** [temporaryPassword] is the backend's generated one, shown once after the reset succeeds. */
    data class Reset(
        val account: Account,
        val isSaving: Boolean = false,
        val temporaryPassword: String? = null,
        val error: String? = null,
    ) : AccountDialog()
    data class Deactivate(val account: Account, val isSaving: Boolean = false) : AccountDialog()
}

data class AccountsUiState(
    val accounts: List<Account> = emptyList(),
    val roles: List<AccountRole> = emptyList(),
    val dialog: AccountDialog = AccountDialog.None,
    /** A failed load or status change; dialog actions report their own errors inside the dialog. */
    val error: String? = null,
)

/** `CreateUserRequest`'s and `PatchUserRequest`'s names for the dialogs' fields. */
private val BACKEND_FIELDS = mapOf(
    "firstName" to AccountField.FIRST_NAME,
    "lastName" to AccountField.LAST_NAME,
    "secondLastName" to AccountField.SECOND_LAST_NAME,
    "username" to AccountField.USERNAME,
    "documentNumber" to AccountField.DOCUMENT_NUMBER,
    "email" to AccountField.EMAIL,
    "phone" to AccountField.PHONE,
    "medicalLicense" to AccountField.MEDICAL_LICENSE,
    "specialistRegistry" to AccountField.SPECIALIST_REGISTRY,
)

private const val REJECTED_DATA_ERROR = "Revisa los datos ingresados"
private const val NAME_MAX_LENGTH = 100
private const val USERNAME_MAX_LENGTH = 50
private const val EMAIL_MAX_LENGTH = 150
private const val ID_MAX_LENGTH = 20

class AccountsViewModel(
    private val accountRepository: AccountRepository,
) : ViewModel() {

    private val dialogState = MutableStateFlow<AccountDialog>(AccountDialog.None)
    private val roles = MutableStateFlow<List<AccountRole>>(emptyList())
    private val error = MutableStateFlow<String?>(null)

    val uiState: StateFlow<AccountsUiState> = combine(
        accountRepository.accounts,
        roles,
        dialogState,
        error,
    ) { accounts, roles, dialog, error ->
        AccountsUiState(accounts = accounts, roles = roles, dialog = dialog, error = error)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AccountsUiState())

    init {
        viewModelScope.launch {
            runReporting("No se pudieron cargar las cuentas") {
                accountRepository.refresh()
                roles.value = accountRepository.roles()
            }
        }
    }

    fun openAddDialog() {
        dialogState.value = AccountDialog.Add(tempPassword = generateTempPassword())
    }

    fun openEditDialog(account: Account) {
        dialogState.value = AccountDialog.Edit(account)
    }

    fun openResetDialog(account: Account) {
        dialogState.value = AccountDialog.Reset(account)
    }

    fun openDeactivateDialog(account: Account) {
        dialogState.value = AccountDialog.Deactivate(account)
    }

    fun closeDialog() {
        dialogState.value = AccountDialog.None
    }

    fun onAddFormChange(form: AddAccountForm) = updateDialog<AccountDialog.Add> {
        it.copy(form = form, error = null, fieldErrors = it.fieldErrors.without(*changedFields(it.form, form)))
    }

    fun onEditProfileChange(profile: AccountProfile) = updateDialog<AccountDialog.Edit> {
        val changed = changedFields(AddAccountForm(profile = it.profile), AddAccountForm(profile = profile))
        it.copy(profile = profile, error = null, fieldErrors = it.fieldErrors.without(*changed))
    }

    private fun changedFields(before: AddAccountForm, after: AddAccountForm): Array<AccountField> =
        AccountField.entries.filter { it.value(before) != it.value(after) }.toTypedArray()

    fun confirmAdd() {
        val dialog = dialogState.value as? AccountDialog.Add ?: return
        if (dialog.isSaving) {
            return
        }
        val form = dialog.form
        val role = form.role
        val failed = checkIdentity(form) + checkProfile(form.profile)
        if (failed.isNotEmpty() || role == null) {
            updateDialog<AccountDialog.Add> { it.copy(error = null, fieldErrors = it.fieldErrors.refused(failed)) }
            return
        }
        updateDialog<AccountDialog.Add> { it.copy(isSaving = true, error = null, fieldErrors = FormErrors()) }
        viewModelScope.launch {
            val newAccount = NewAccount(
                firstName = form.firstName.trim(),
                lastName = form.lastName.trim(),
                secondLastName = form.secondLastName.trim(),
                username = form.username.trim(),
                documentType = form.documentType,
                documentNumber = form.documentNumber.trim(),
                roleCode = role.code,
                profile = form.profile.trimmed(),
            )
            try {
                accountRepository.addAccount(newAccount, dialog.tempPassword)
                dialogState.value = AccountDialog.None
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val rejected = rejectedFields(e)
                val message = when ((e as? ApiException)?.error) {
                    is ApiError.Conflict -> "Ya existe una cuenta con ese usuario, documento, CMP o RNE"
                    is ApiError.Validation -> REJECTED_DATA_ERROR.takeIf { rejected.isEmpty() }
                    else -> "No se pudo crear la cuenta"
                }
                updateDialog<AccountDialog.Add> {
                    it.copy(isSaving = false, error = message, fieldErrors = it.fieldErrors.refused(rejected))
                }
            }
        }
    }

    fun confirmEdit() {
        val dialog = dialogState.value as? AccountDialog.Edit ?: return
        if (dialog.isSaving) {
            return
        }
        // Values already on the account are left alone, so an old one can't block changing another field.
        val unchanged = AccountField.entries -
            changedFields(AddAccountForm(profile = dialog.account.profile), AddAccountForm(profile = dialog.profile)).toSet()
        val failed = checkProfile(dialog.profile) - unchanged.toSet()
        if (failed.isNotEmpty()) {
            updateDialog<AccountDialog.Edit> { it.copy(error = null, fieldErrors = it.fieldErrors.refused(failed)) }
            return
        }
        updateDialog<AccountDialog.Edit> { it.copy(isSaving = true, error = null, fieldErrors = FormErrors()) }
        viewModelScope.launch {
            try {
                accountRepository.updateAccount(dialog.account.id, dialog.profile.trimmed())
                dialogState.value = AccountDialog.None
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val rejected = rejectedFields(e)
                val message = when ((e as? ApiException)?.error) {
                    is ApiError.Conflict -> "Ese CMP o RNE ya esta registrado en otra cuenta"
                    is ApiError.Validation -> REJECTED_DATA_ERROR.takeIf { rejected.isEmpty() }
                    else -> "No se pudieron guardar los cambios"
                }
                updateDialog<AccountDialog.Edit> {
                    it.copy(isSaving = false, error = message, fieldErrors = it.fieldErrors.refused(rejected))
                }
            }
        }
    }

    private fun rejectedFields(e: Exception): Map<AccountField, String> =
        ((e as? ApiException)?.error as? ApiError.Validation)?.toFieldErrors(BACKEND_FIELDS).orEmpty()

    private fun checkIdentity(form: AddAccountForm): Map<AccountField, String> = failedChecks(
        AccountField.FIRST_NAME to (requiredText(form.firstName) ?: maxLength(form.firstName, NAME_MAX_LENGTH)),
        AccountField.LAST_NAME to (requiredText(form.lastName) ?: maxLength(form.lastName, NAME_MAX_LENGTH)),
        AccountField.SECOND_LAST_NAME to maxLength(form.secondLastName, NAME_MAX_LENGTH),
        AccountField.USERNAME to (requiredText(form.username) ?: maxLength(form.username, USERNAME_MAX_LENGTH)),
        AccountField.DOCUMENT_NUMBER to (requiredText(form.documentNumber) ?: checkDocument(form.documentType, form.documentNumber)),
        AccountField.ROLE to requiredChoice(form.role),
    )

    private fun checkDocument(type: AccountDocumentType, number: String): String? =
        if (type == AccountDocumentType.NID) dni(number) else maxLength(number, ID_MAX_LENGTH)

    private fun checkProfile(profile: AccountProfile): Map<AccountField, String> = failedChecks(
        AccountField.EMAIL to (email(profile.email) ?: maxLength(profile.email, EMAIL_MAX_LENGTH)),
        AccountField.PHONE to phone(profile.phone),
        AccountField.MEDICAL_LICENSE to maxLength(profile.medicalLicense, ID_MAX_LENGTH),
        AccountField.SPECIALIST_REGISTRY to maxLength(profile.specialistRegistry, ID_MAX_LENGTH),
    )

    private fun AccountProfile.trimmed() = AccountProfile(
        email = email.trim(),
        phone = phone.trim(),
        medicalLicense = medicalLicense.trim(),
        specialistRegistry = specialistRegistry.trim(),
    )

    /** First call resets and shows the new password; once it's shown, the same button closes the dialog. */
    fun confirmReset() {
        val dialog = dialogState.value as? AccountDialog.Reset ?: return
        if (dialog.temporaryPassword != null) {
            dialogState.value = AccountDialog.None
            return
        }
        if (dialog.isSaving) {
            return
        }
        updateDialog<AccountDialog.Reset> { it.copy(isSaving = true, error = null) }
        viewModelScope.launch {
            try {
                val password = accountRepository.resetPassword(dialog.account.id)
                updateDialog<AccountDialog.Reset> { it.copy(isSaving = false, temporaryPassword = password) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                updateDialog<AccountDialog.Reset> { it.copy(isSaving = false, error = "No se pudo restablecer la contraseña") }
            }
        }
    }

    fun confirmDeactivate() {
        val dialog = dialogState.value as? AccountDialog.Deactivate ?: return
        if (dialog.isSaving) {
            return
        }
        dialogState.value = dialog.copy(isSaving = true)
        viewModelScope.launch {
            runReporting("No se pudo desactivar la cuenta") { accountRepository.deactivate(dialog.account.id) }
            dialogState.value = AccountDialog.None
        }
    }

    /** Direct action, no confirm dialog -- matches the mock's own reactivateAccount(), which has none either. */
    fun reactivate(account: Account) {
        viewModelScope.launch {
            runReporting("No se pudo reactivar la cuenta") { accountRepository.reactivate(account.id) }
        }
    }

    /** Runs [block], showing [message] as the screen's error if it fails and clearing a previous one if it succeeds. */
    private suspend fun runReporting(message: String, block: suspend () -> Unit) {
        try {
            block()
            error.value = null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error.value = message
        }
    }

    private inline fun <reified T : AccountDialog> updateDialog(crossinline transform: (T) -> T) = dialogState.update {
        if (it is T) transform(it) else it
    }
}

private const val TEMP_PASSWORD_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghjkmnpqrstuvwxyz23456789"

private fun generateTempPassword(): String {
    val first = (1..3).map { TEMP_PASSWORD_CHARS.random(Random) }.joinToString("")
    val second = (1..4).map { TEMP_PASSWORD_CHARS.random(Random) }.joinToString("")
    return "$first-$second"
}
