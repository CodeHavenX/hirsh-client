package com.cramsan.hirsh.ui.forms

import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class FieldChecksTest {

    private val today = LocalDate(2026, 6, 18)

    @Test
    fun `required checks refuse blank text and a missing choice`() {
        assertEquals(REQUIRED_TEXT, requiredText("  "))
        assertNull(requiredText("x"))
        assertEquals(REQUIRED_CHOICE, requiredChoice(null))
        assertNull(requiredChoice("x"))
    }

    @Test
    fun `maxLength ignores surrounding spaces and names the limit`() {
        assertNull(maxLength(" abc ", 3))
        assertEquals("Usa 3 caracteres como maximo", maxLength("abcd", 3))
    }

    @Test
    fun `dni needs exactly eight digits`() {
        listOf("45678901", " 45678901 ", "").forEach { assertNull(dni(it), it) }
        listOf("4567890", "456789012", "4567890A").forEach { assertEquals(INVALID_DNI, dni(it), it) }
    }

    @Test
    fun `phone accepts the usual ways of writing one`() {
        listOf("987-654-321", "+51 987 654 321", "(01) 555-0100", "555-0100", "").forEach { assertNull(phone(it), it) }
        listOf("no tiene", "12345", "987654321 anexo 3").forEach { assertEquals(INVALID_PHONE, phone(it), it) }
        assertEquals("Usa 20 caracteres como maximo", phone("123456789012345678901"))
    }

    @Test
    fun `email needs a name, an at sign and a domain`() {
        listOf("a@b.pe", "ana.torres@hospital.gob.pe", "").forEach { assertNull(email(it), it) }
        listOf("ana", "ana@hospital", "a b@c.pe", "@c.pe").forEach { assertEquals(INVALID_EMAIL, email(it), it) }
    }

    @Test
    fun `date tells a wrong format from a date that does not exist`() {
        listOf("12/05/1990", "1/7/2026", "29/02/2024", "").forEach { assertNull(date(it), it) }
        listOf("1990-05-12", "12/05/90", "12051990", "hoy").forEach { assertEquals(INVALID_DATE_FORMAT, date(it), it) }
        listOf("31/02/2026", "05/13/1990", "29/02/2023").forEach { assertEquals(NONEXISTENT_DATE, date(it), it) }
    }

    @Test
    fun `birthDate refuses the future and implausible years`() {
        assertNull(birthDate("18/06/2026", today))
        assertEquals(FUTURE_BIRTH_DATE, birthDate("19/06/2026", today))
        assertEquals(IMPLAUSIBLE_BIRTH_YEAR, birthDate("12/05/0990", today))
        assertEquals(INVALID_DATE_FORMAT, birthDate("12/05/90", today))
    }
}
