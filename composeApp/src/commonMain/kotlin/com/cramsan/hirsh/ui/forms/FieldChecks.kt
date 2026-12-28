package com.cramsan.hirsh.ui.forms

import kotlinx.datetime.LocalDate

/*
 * Checks shared by every form. Each returns the message to show under the field, saying how to fix
 * it, or null when the value is fine. Except for [requiredText] and [requiredChoice], a blank value
 * passes, so the same checks work on optional fields.
 */

internal const val REQUIRED_TEXT = "Completa este campo"
internal const val REQUIRED_CHOICE = "Selecciona una opcion"
internal const val INVALID_DNI = "El DNI debe tener 8 digitos"
internal const val INVALID_PHONE = "Ingresa un telefono valido, por ejemplo 987-654-321"
internal const val INVALID_EMAIL = "Ingresa un correo valido, por ejemplo nombre@hospital.pe"
internal const val INVALID_DATE_FORMAT = "Usa el formato DD/MM/AAAA, por ejemplo 12/05/1990"
internal const val NONEXISTENT_DATE = "Esa fecha no existe. Revisa el dia y el mes"
internal const val FUTURE_BIRTH_DATE = "La fecha de nacimiento no puede ser futura"
internal const val IMPLAUSIBLE_BIRTH_YEAR = "Revisa el año de nacimiento"

private const val DNI_LENGTH = 8
private const val MIN_PHONE_DIGITS = 6
private const val PHONE_MAX_LENGTH = 20
private const val OLDEST_BIRTH_YEAR = 1900
private val DATE_FORMAT = Regex("""(\d{1,2})/(\d{1,2})/(\d{4})""")
private val PHONE_CHARACTERS = Regex("""[0-9+() \-]+""")
private val EMAIL_FORMAT = Regex("""[^@\s]+@[^@\s]+\.[^@\s]+""")

fun requiredText(value: String): String? = REQUIRED_TEXT.takeIf { value.isBlank() }

fun requiredChoice(value: Any?): String? = REQUIRED_CHOICE.takeIf { value == null }

fun maxLength(value: String, max: Int): String? = "Usa $max caracteres como maximo".takeIf { value.trim().length > max }

fun dni(value: String): String? {
    val trimmed = value.trim()
    return INVALID_DNI.takeIf { trimmed.isNotEmpty() && (trimmed.length != DNI_LENGTH || trimmed.any { it !in '0'..'9' }) }
}

fun phone(value: String): String? {
    val trimmed = value.trim()
    if (trimmed.isEmpty()) return null
    val valid = PHONE_CHARACTERS.matches(trimmed) && trimmed.count { it in '0'..'9' } >= MIN_PHONE_DIGITS
    return if (valid) maxLength(trimmed, PHONE_MAX_LENGTH) else INVALID_PHONE
}

fun email(value: String): String? = INVALID_EMAIL.takeIf { value.isNotBlank() && !EMAIL_FORMAT.matches(value.trim()) }

/** A real calendar date written as `dd/MM/yyyy`. */
fun date(value: String): String? = when {
    value.isBlank() -> null
    !DATE_FORMAT.matches(value.trim()) -> INVALID_DATE_FORMAT
    value.toDisplayDate() == null -> NONEXISTENT_DATE
    else -> null
}

fun birthDate(value: String, today: LocalDate): String? {
    date(value)?.let { return it }
    val date = value.toDisplayDate() ?: return null
    return when {
        date > today -> FUTURE_BIRTH_DATE
        date.year < OLDEST_BIRTH_YEAR -> IMPLAUSIBLE_BIRTH_YEAR
        else -> null
    }
}

/** The date written here as `dd/MM/yyyy`, or null if it isn't one. */
internal fun String.toDisplayDate(): LocalDate? {
    val (day, month, year) = DATE_FORMAT.matchEntire(trim())?.destructured ?: return null
    return try {
        LocalDate(year.toInt(), month.toInt(), day.toInt())
    } catch (e: IllegalArgumentException) {
        null
    }
}
