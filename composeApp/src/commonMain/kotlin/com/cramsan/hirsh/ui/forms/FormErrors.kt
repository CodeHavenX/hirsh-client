package com.cramsan.hirsh.ui.forms

import com.cramsan.hirsh.network.ApiError

/**
 * What is wrong with a form, per field. [F] is whatever the form uses to name its fields, usually an
 * enum. [messages] are in the order the fields appear on screen.
 */
data class FormErrors<F : Any>(
    val messages: Map<F, String> = emptyMap(),
    /** The field to bring into view after a refused submit. */
    val firstInvalid: F? = null,
    /** Counts refused submits, so submitting again with the same mistakes scrolls to them again. */
    val attempt: Int = 0,
) {
    val isEmpty: Boolean get() = messages.isEmpty()

    /** One line to show beside the submit button, whose fields may be scrolled out of view. */
    val summary: String?
        get() = when (messages.size) {
            0 -> null
            1 -> "Revisa el campo marcado"
            else -> "Revisa los ${messages.size} campos marcados"
        }

    operator fun get(field: F): String? = messages[field]

    /** The state after a submit refused because of [messages]. */
    fun refused(messages: Map<F, String>): FormErrors<F> = FormErrors(messages, messages.keys.firstOrNull(), attempt + 1)

    /** Editing a field drops its own error and leaves the others. */
    fun without(vararg fields: F): FormErrors<F> = copy(messages = messages - fields.toSet())

    /** Renames each field, dropping those [transform] maps to null; for forms whose rows can be removed. */
    fun mapFields(transform: (F) -> F?): FormErrors<F> = copy(
        messages = messages.entries.mapNotNull { (field, message) -> transform(field)?.let { it to message } }.toMap(),
        firstInvalid = firstInvalid?.let(transform),
    )
}

/** Keeps the fields whose check failed; a null message means the field is fine. */
fun <F : Any> failedChecks(vararg checks: Pair<F, String?>): Map<F, String> = buildMap {
    checks.forEach { (field, message) -> if (message != null) put(field, message) }
}

/**
 * The rejected fields this form knows, given the [names] the backend uses for them. The backend's own
 * messages are framework defaults, not written for users, so they aren't shown.
 */
fun <F : Any> ApiError.Validation.toFieldErrors(names: Map<String, F>): Map<F, String> =
    names.entries.filter { it.key in fields }.associate { it.value to SERVER_REJECTED_VALUE }

internal const val SERVER_REJECTED_VALUE = "El servidor no acepto este valor. Corrigelo e intenta de nuevo"
