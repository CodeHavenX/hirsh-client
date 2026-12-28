package com.cramsan.hirsh.ui.screens.accounts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cramsan.hirsh.model.Account
import com.cramsan.hirsh.model.AccountDocumentType
import com.cramsan.hirsh.model.AccountProfile
import com.cramsan.hirsh.model.AccountRole
import com.cramsan.hirsh.model.AccountStatus
import com.cramsan.hirsh.model.isAdmin
import com.cramsan.hirsh.model.rolesLabel
import com.cramsan.hirsh.model.toDisplayLabel
import com.cramsan.hirsh.ui.components.AdminOnlyNote
import com.cramsan.hirsh.ui.components.BadgeTone
import com.cramsan.hirsh.ui.components.DataTable
import com.cramsan.hirsh.ui.components.DataTableColumn
import com.cramsan.hirsh.ui.components.FormTextField
import com.cramsan.hirsh.ui.components.PageHeader
import com.cramsan.hirsh.ui.components.PrimaryButton
import com.cramsan.hirsh.ui.components.RequiredFieldLabel
import com.cramsan.hirsh.ui.components.SecondaryButton
import com.cramsan.hirsh.ui.components.SelectField
import com.cramsan.hirsh.ui.components.StatusBadge
import com.cramsan.hirsh.ui.components.TableAction
import com.cramsan.hirsh.ui.components.TableActions
import com.cramsan.hirsh.ui.components.instantDialogProperties
import com.cramsan.hirsh.ui.forms.FormErrorSummary
import com.cramsan.hirsh.ui.forms.FormErrors
import com.cramsan.hirsh.ui.forms.revealWhenInvalid
import com.cramsan.hirsh.ui.theme.HissInk2
import com.cramsan.hirsh.ui.theme.HissWarn
import com.cramsan.hirsh.util.formatDateTime
import org.koin.compose.viewmodel.koinViewModel

private val CellFontSize = 13.sp
private val FIELD_PAIR_WIDTH = 400.dp

/** [onBack] is null when opened from the menu, with no page to go back to. */
@Composable
fun AccountsScreen(
    onBack: (() -> Unit)? = null,
    viewModel: AccountsViewModel = koinViewModel(),
) {
    val uiState by viewModel.uiState.collectAsState()

    AccountsScreenContent(
        uiState = uiState,
        onBack = onBack,
        onOpenAddDialog = viewModel::openAddDialog,
        onOpenEditDialog = viewModel::openEditDialog,
        onOpenResetDialog = viewModel::openResetDialog,
        onOpenDeactivateDialog = viewModel::openDeactivateDialog,
        onReactivate = viewModel::reactivate,
        onCloseDialog = viewModel::closeDialog,
        onAddFormChange = viewModel::onAddFormChange,
        onEditProfileChange = viewModel::onEditProfileChange,
        onConfirmAdd = viewModel::confirmAdd,
        onConfirmEdit = viewModel::confirmEdit,
        onConfirmReset = viewModel::confirmReset,
        onConfirmDeactivate = viewModel::confirmDeactivate,
    )
}

/** All rendering lives here, taking [uiState] as plain data, so `*Previews.kt` never needs a real ViewModel. */
@Composable
internal fun AccountsScreenContent(
    uiState: AccountsUiState,
    onOpenAddDialog: () -> Unit,
    onOpenEditDialog: (Account) -> Unit,
    onOpenResetDialog: (Account) -> Unit,
    onOpenDeactivateDialog: (Account) -> Unit,
    onReactivate: (Account) -> Unit,
    onCloseDialog: () -> Unit,
    onAddFormChange: (AddAccountForm) -> Unit,
    onEditProfileChange: (AccountProfile) -> Unit,
    onConfirmAdd: () -> Unit,
    onConfirmEdit: () -> Unit,
    onConfirmReset: () -> Unit,
    onConfirmDeactivate: () -> Unit,
    onBack: (() -> Unit)? = null,
) {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp).testTag("screen_scroll_container"),
    ) {
        PageHeader("Cuentas de usuario", actionGap = 10.dp) {
            onBack?.let {
                SecondaryButton(
                    text = "‹ Volver",
                    onClick = it,
                    modifier = Modifier.testTag("accounts_back_button"),
                )
            }
            PrimaryButton(
                text = "+ Agregar cuenta",
                onClick = onOpenAddDialog,
                modifier = Modifier.testTag("accounts_add_button"),
            )
        }

        AdminOnlyNote(modifier = Modifier.padding(vertical = 4.dp))

        uiState.error?.let {
            Text(it, fontSize = 12.sp, color = HissWarn, modifier = Modifier.padding(top = 8.dp).testTag("accounts_error"))
        }

        Column(modifier = Modifier.padding(top = 12.dp)) {
            DataTable(
                columns = accountColumns(
                    onEdit = onOpenEditDialog,
                    onReset = onOpenResetDialog,
                    onDeactivate = onOpenDeactivateDialog,
                    onReactivate = onReactivate,
                ),
                rows = uiState.accounts,
                rowAlpha = { account -> if (account.status == AccountStatus.ACTIVE) 1f else 0.5f },
                rowTestTag = { account -> "account_row_${account.username}" },
            )
        }
    }

    when (val dialog = uiState.dialog) {
        is AccountDialog.None -> Unit
        is AccountDialog.Add -> AddAccountDialog(dialog, uiState.roles, onCloseDialog, onAddFormChange, onConfirmAdd)
        is AccountDialog.Edit -> EditAccountDialog(dialog, onCloseDialog, onEditProfileChange, onConfirmEdit)
        is AccountDialog.Reset -> ResetPasswordDialog(dialog, onCloseDialog, onConfirmReset)
        is AccountDialog.Deactivate -> DeactivateAccountDialog(dialog, onCloseDialog, onConfirmDeactivate)
    }
}

private fun accountColumns(
    onEdit: (Account) -> Unit,
    onReset: (Account) -> Unit,
    onDeactivate: (Account) -> Unit,
    onReactivate: (Account) -> Unit,
): List<DataTableColumn<Account>> = listOf(
    DataTableColumn(label = "Nombre", weight = 1.6f) { account ->
        Text(account.name, fontSize = CellFontSize, fontWeight = FontWeight.SemiBold)
    },
    DataTableColumn(label = "Usuario", weight = 1f) { account ->
        Text(account.username, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
    },
    DataTableColumn(label = "Rol", weight = 1.2f) { account -> Text(account.rolesLabel, fontSize = CellFontSize) },
    DataTableColumn(label = "Estado", weight = 1f) { account ->
        StatusBadge(
            text = account.status.toDisplayLabel(),
            tone = if (account.status == AccountStatus.ACTIVE) BadgeTone.Done else BadgeTone.Off,
        )
    },
    DataTableColumn(label = "Ultimo acceso", weight = 1.2f) { account ->
        Text(account.lastAccess?.let { formatDateTime(it) } ?: "—", fontSize = CellFontSize)
    },
    DataTableColumn(label = "Acciones", weight = 2f) { account ->
        AccountActions(account, onEdit, onReset, onDeactivate, onReactivate)
    },
)

@Composable
private fun AccountActions(
    account: Account,
    onEdit: (Account) -> Unit,
    onReset: (Account) -> Unit,
    onDeactivate: (Account) -> Unit,
    onReactivate: (Account) -> Unit,
) {
    when {
        account.isAdmin -> Text("—", fontSize = CellFontSize, color = HissInk2)
        account.status == AccountStatus.ACTIVE -> TableActions(
            listOf(
                TableAction("Editar", "account_edit_${account.username}") { onEdit(account) },
                TableAction("Reset clave", "account_reset_${account.username}") { onReset(account) },
                TableAction("Desactivar", "account_deactivate_${account.username}", HissWarn) { onDeactivate(account) },
            ),
        )
        else -> TableActions(listOf(TableAction("Reactivar", "account_reactivate_${account.username}") { onReactivate(account) }))
    }
}

/** Two fields of a dialog in one line, or in two where halving its width leaves too little to read, as on a phone. */
@Composable
private fun FieldPair(first: @Composable (Modifier) -> Unit, second: @Composable (Modifier) -> Unit) {
    BoxWithConstraints {
        if (maxWidth < FIELD_PAIR_WIDTH) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                first(Modifier.fillMaxWidth())
                second(Modifier.fillMaxWidth())
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                first(Modifier.weight(1f))
                second(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun AddAccountDialog(
    dialog: AccountDialog.Add,
    roles: List<AccountRole>,
    onCloseDialog: () -> Unit,
    onFormChange: (AddAccountForm) -> Unit,
    onConfirmAdd: () -> Unit,
) {
    val form = dialog.form
    AlertDialog(
        onDismissRequest = onCloseDialog,
        properties = instantDialogProperties(),
        title = { Text("Agregar cuenta", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.verticalScroll(rememberScrollState()).testTag("dialog_scroll_container"),
            ) {
                DialogField(form.firstName, { onFormChange(form.copy(firstName = it)) }, "Nombres", "account_add_first_name_field", dialog.fieldErrors, AccountField.FIRST_NAME, required = true)
                FieldPair(
                    first = {
                        DialogField(
                            form.lastName,
                            { onFormChange(form.copy(lastName = it)) },
                            "Apellido paterno",
                            "account_add_last_name_field",
                            dialog.fieldErrors,
                            AccountField.LAST_NAME,
                            required = true,
                            modifier = it,
                        )
                    },
                    second = {
                        DialogField(
                            form.secondLastName,
                            { onFormChange(form.copy(secondLastName = it)) },
                            "Apellido materno",
                            "account_add_second_last_name_field",
                            dialog.fieldErrors,
                            AccountField.SECOND_LAST_NAME,
                            modifier = it,
                        )
                    },
                )
                DialogField(form.username, { onFormChange(form.copy(username = it)) }, "Usuario", "account_add_username_field", dialog.fieldErrors, AccountField.USERNAME, required = true)
                FieldPair(
                    first = {
                        SelectField(
                            label = { Text("Tipo de documento") },
                            options = AccountDocumentType.entries.map { it.toDisplayLabel() },
                            selected = form.documentType.toDisplayLabel(),
                            onSelect = { label ->
                                AccountDocumentType.entries.firstOrNull { it.toDisplayLabel() == label }
                                    ?.let { onFormChange(form.copy(documentType = it)) }
                            },
                            testTag = "account_add_document_type_field",
                            modifier = it,
                        )
                    },
                    second = {
                        DialogField(
                            form.documentNumber,
                            { onFormChange(form.copy(documentNumber = it)) },
                            "Numero de documento",
                            "account_add_document_number_field",
                            dialog.fieldErrors,
                            AccountField.DOCUMENT_NUMBER,
                            required = true,
                            modifier = it,
                        )
                    },
                )
                SelectField(
                    label = { RequiredFieldLabel("Rol") },
                    options = roles.map { it.name },
                    selected = form.role?.name.orEmpty(),
                    onSelect = { name -> roles.firstOrNull { it.name == name }?.let { onFormChange(form.copy(role = it)) } },
                    testTag = "account_add_role_field",
                    error = dialog.fieldErrors[AccountField.ROLE],
                    modifier = Modifier.revealWhenInvalid(dialog.fieldErrors, AccountField.ROLE),
                )
                ProfileFields(form.profile, { onFormChange(form.copy(profile = it)) }, dialog.fieldErrors, tagPrefix = "account_add")
                FormTextField(
                    value = dialog.tempPassword,
                    onValueChange = {},
                    label = { RequiredFieldLabel("Contraseña temporal") },
                    readOnly = true,
                    modifier = Modifier.fillMaxWidth().testTag("account_add_temp_password_field"),
                )
                Text(
                    "Se le pedira cambiar la contraseña en el primer inicio de sesion.",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    color = HissInk2,
                )
                FormErrorSummary(dialog.fieldErrors, dialog.error)
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirmAdd,
                enabled = !dialog.isSaving,
                modifier = Modifier.testTag("account_add_confirm_button"),
            ) { Text("Crear cuenta") }
        },
        dismissButton = {
            TextButton(onClick = onCloseDialog, modifier = Modifier.testTag("account_add_cancel_button")) { Text("Cancelar") }
        },
    )
}

@Composable
private fun EditAccountDialog(
    dialog: AccountDialog.Edit,
    onCloseDialog: () -> Unit,
    onProfileChange: (AccountProfile) -> Unit,
    onConfirmEdit: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onCloseDialog,
        properties = instantDialogProperties(),
        title = { Text("Editar cuenta · ${dialog.account.name}", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.verticalScroll(rememberScrollState()).testTag("dialog_scroll_container"),
            ) {
                Text(
                    "Usuario: ${dialog.account.username}. El nombre y el usuario no se pueden cambiar.",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    color = HissInk2,
                )
                ProfileFields(dialog.profile, onProfileChange, dialog.fieldErrors, tagPrefix = "account_edit")
                FormErrorSummary(dialog.fieldErrors, dialog.error)
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirmEdit,
                enabled = !dialog.isSaving,
                modifier = Modifier.testTag("account_edit_confirm_button"),
            ) { Text("Guardar cambios") }
        },
        dismissButton = {
            TextButton(onClick = onCloseDialog, modifier = Modifier.testTag("account_edit_cancel_button")) { Text("Cancelar") }
        },
    )
}

/** The optional contact and registry fields both dialogs share; see [AccountProfile]. */
@Composable
private fun ProfileFields(
    profile: AccountProfile,
    onChange: (AccountProfile) -> Unit,
    errors: FormErrors<AccountField>,
    tagPrefix: String,
) {
    FieldPair(
        first = {
            DialogField(
                profile.email,
                { onChange(profile.copy(email = it)) },
                "Correo",
                "${tagPrefix}_email_field",
                errors,
                AccountField.EMAIL,
                modifier = it,
            )
        },
        second = {
            DialogField(
                profile.phone,
                { onChange(profile.copy(phone = it)) },
                "Telefono",
                "${tagPrefix}_phone_field",
                errors,
                AccountField.PHONE,
                modifier = it,
            )
        },
    )
    FieldPair(
        first = {
            DialogField(
                profile.medicalLicense,
                { onChange(profile.copy(medicalLicense = it)) },
                "CMP",
                "${tagPrefix}_cmp_field",
                errors,
                AccountField.MEDICAL_LICENSE,
                modifier = it,
            )
        },
        second = {
            DialogField(
                profile.specialistRegistry,
                { onChange(profile.copy(specialistRegistry = it)) },
                "RNE",
                "${tagPrefix}_rne_field",
                errors,
                AccountField.SPECIALIST_REGISTRY,
                modifier = it,
            )
        },
    )
}

@Composable
private fun DialogField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    testTag: String,
    errors: FormErrors<AccountField>,
    field: AccountField,
    required: Boolean = false,
    modifier: Modifier = Modifier.fillMaxWidth(),
) {
    FormTextField(
        value = value,
        onValueChange = onValueChange,
        label = { if (required) RequiredFieldLabel(label) else Text(label) },
        error = errors[field],
        modifier = modifier.revealWhenInvalid(errors, field).testTag(testTag),
    )
}

@Composable
private fun ResetPasswordDialog(
    dialog: AccountDialog.Reset,
    onCloseDialog: () -> Unit,
    onConfirmReset: () -> Unit,
) {
    val password = dialog.temporaryPassword
    AlertDialog(
        onDismissRequest = onCloseDialog,
        properties = instantDialogProperties(),
        title = { Text("Reset contraseña · ${dialog.account.name}", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (password == null) {
                    Text(
                        "Se generara una nueva contraseña temporal y la actual dejara de funcionar.",
                        fontSize = 13.sp,
                        color = HissInk2,
                    )
                } else {
                    FormTextField(
                        value = password,
                        onValueChange = {},
                        label = { Text("Nueva contraseña temporal") },
                        readOnly = true,
                        modifier = Modifier.fillMaxWidth().testTag("account_reset_password_field"),
                    )
                    Text(
                        "Entregala al usuario: no se volvera a mostrar. Debera cambiarla en su proximo inicio de sesion.",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        color = HissInk2,
                    )
                }
                if (dialog.error != null) {
                    Text(dialog.error, fontSize = 12.sp, color = HissWarn)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirmReset,
                enabled = !dialog.isSaving,
                modifier = Modifier.testTag("account_reset_confirm_button"),
            ) { Text(if (password == null) "Confirmar reset" else "Listo") }
        },
        dismissButton = {
            if (password == null) {
                TextButton(onClick = onCloseDialog, modifier = Modifier.testTag("account_reset_cancel_button")) { Text("Cancelar") }
            }
        },
    )
}

@Composable
private fun DeactivateAccountDialog(
    dialog: AccountDialog.Deactivate,
    onCloseDialog: () -> Unit,
    onConfirmDeactivate: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onCloseDialog,
        properties = instantDialogProperties(),
        title = { Text("Desactivar cuenta", fontWeight = FontWeight.Bold) },
        text = {
            Text(
                "¿Desactivar la cuenta de ${dialog.account.name}? El usuario no podra iniciar sesion. " +
                    "Sus evoluciones e historias clinicas previas se mantendran intactas y visibles. " +
                    "Un administrador puede reactivar la cuenta en cualquier momento.",
                fontSize = 13.sp,
                color = HissInk2,
            )
        },
        confirmButton = {
            OutlinedButton(
                onClick = onConfirmDeactivate,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = HissWarn),
                modifier = Modifier.testTag("account_deactivate_confirm_button"),
            ) { Text("Desactivar") }
        },
        dismissButton = {
            TextButton(onClick = onCloseDialog, modifier = Modifier.testTag("account_deactivate_cancel_button")) { Text("Cancelar") }
        },
    )
}
