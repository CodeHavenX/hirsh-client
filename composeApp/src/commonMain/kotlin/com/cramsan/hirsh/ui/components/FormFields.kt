package com.cramsan.hirsh.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cramsan.hirsh.ui.theme.HissAccent
import com.cramsan.hirsh.ui.theme.HissFaint
import com.cramsan.hirsh.ui.theme.HissInk2
import com.cramsan.hirsh.ui.theme.HissRadiusDefault

/**
 * Shared shape/text size for every `OutlinedTextField`/`SelectField` on a
 * two-column form screen (patient register/edit, admision) -- pulled out once
 * three near-identical form screens had each defined their own copy.
 */
val FieldFontSize = 13.sp
val fieldShape = RoundedCornerShape(HissRadiusDefault)

private val LocalFieldsLocked = compositionLocalOf { false }

/** Whether a [LockedFields] around this holds changes back. For what changes a form without being one of the fields here. */
val fieldsLocked: Boolean
    @Composable get() = LocalFieldsLocked.current

/**
 * While [locked], the fields in [content] take no input. For a form that closes once saved: what is
 * typed during the save wouldn't be in it. They keep their looks and the focus, as saves are short.
 */
@Composable
fun LockedFields(locked: Boolean, content: @Composable () -> Unit) =
    CompositionLocalProvider(LocalFieldsLocked provides locked, content = content)

@Composable
fun FormSectionCaption(text: String) {
    Column {
        Text(
            text.uppercase(),
            fontFamily = FontFamily.Monospace,
            fontSize = 10.sp,
            letterSpacing = 0.8.sp,
            fontWeight = FontWeight.Medium,
            color = HissAccent,
        )
        HorizontalDivider(modifier = Modifier.padding(top = 6.dp), color = HissFaint)
    }
}

@Composable
fun RequiredFieldLabel(text: String) {
    Text(
        buildAnnotatedString {
            append(text)
            withStyle(SpanStyle(color = HissAccent)) { append(" *") }
        },
        fontSize = 12.sp,
    )
}

/**
 * Label for an optional field; [RequiredFieldLabel] marks a mandatory one. Mirrors `.field label`'s
 * resolved style (`font-size:12px; color: var(--ink2); font-weight:500`).
 */
@Composable
fun FieldLabel(text: String) {
    Text(text, fontSize = 12.sp, color = HissInk2, fontWeight = FontWeight.Medium)
}

/**
 * Standard single-line form input. Always single-line, so Enter/Tab can't put a line break into
 * a value like a name or a DNI -- use [FormTextArea] for free text that may span lines. [error] marks
 * the field as invalid and is shown under it.
 */
@Composable
fun FormTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: @Composable (() -> Unit)? = null,
    placeholder: String? = null,
    enabled: Boolean = true,
    readOnly: Boolean = false,
    error: String? = null,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier,
        enabled = enabled,
        readOnly = readOnly || fieldsLocked,
        label = label,
        placeholder = placeholder?.let { { Text(it, fontSize = FieldFontSize) } },
        textStyle = MaterialTheme.typography.bodyMedium.copy(fontSize = FieldFontSize),
        shape = fieldShape,
        isError = error != null,
        supportingText = errorText(error),
        singleLine = true,
        visualTransformation = visualTransformation,
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
    )
}

/**
 * The slot is null, not empty, without an error: an empty one would still reserve a line. The text is an
 * element of its own for screen readers, as the field it belongs to only tells them its value.
 */
private fun errorText(error: String?): (@Composable () -> Unit)? =
    error?.let { { Text(it, fontSize = 11.sp, modifier = Modifier.semantics(mergeDescendants = true) {}) } }

/** Multi-line counterpart of [FormTextField], for free text. Grows past [minLines] as needed. */
@Composable
fun FormTextArea(
    value: String,
    onValueChange: (String) -> Unit,
    minLines: Int,
    modifier: Modifier = Modifier,
    label: @Composable (() -> Unit)? = null,
    placeholder: String? = null,
    enabled: Boolean = true,
    readOnly: Boolean = false,
    error: String? = null,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier,
        enabled = enabled,
        readOnly = readOnly || fieldsLocked,
        label = label,
        placeholder = placeholder?.let { { Text(it, fontSize = FieldFontSize) } },
        textStyle = MaterialTheme.typography.bodyMedium.copy(fontSize = FieldFontSize),
        shape = fieldShape,
        isError = error != null,
        supportingText = errorText(error),
        minLines = minLines,
    )
}

/**
 * [testTag], when given, tags the field itself (for opening the dropdown) and each
 * [DropdownMenuItem] as `"${testTag}_option_<index>"` -- cmp-bridge's click operation is
 * tag-only with no text-based fallback, so a caller that needs an e2e test to actually pick an
 * option (not just open the dropdown) must pass this rather than tagging [modifier] directly.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SelectField(
    label: @Composable () -> Unit,
    options: List<String>,
    selected: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
    testTag: String? = null,
    enabled: Boolean = true,
    error: String? = null,
) {
    var expanded by remember { mutableStateOf(false) }
    val canOpen = enabled && !fieldsLocked
    ExposedDropdownMenuBox(
        expanded = expanded && canOpen,
        onExpandedChange = { expanded = it && canOpen },
        modifier = (if (testTag != null) modifier.testTag(testTag) else modifier).fillMaxWidth(),
    ) {
        OutlinedTextField(
            value = selected,
            onValueChange = {},
            readOnly = true,
            enabled = enabled,
            label = label,
            textStyle = MaterialTheme.typography.bodyMedium.copy(fontSize = FieldFontSize),
            shape = fieldShape,
            isError = error != null,
            supportingText = errorText(error),
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded && canOpen) },
            modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable, enabled = canOpen).fillMaxWidth(),
        )
        ExposedDropdownMenu(
            expanded = expanded && canOpen,
            onDismissRequest = { expanded = false },
            modifier = Modifier.testTag("dropdown_scroll_container"),
        ) {
            options.forEachIndexed { index, option ->
                DropdownMenuItem(
                    text = { Text(option) },
                    onClick = {
                        onSelect(option)
                        expanded = false
                    },
                    modifier = if (testTag != null) Modifier.testTag("${testTag}_option_$index") else Modifier,
                )
            }
        }
    }
}
