package com.cramsan.hirsh.ui.forms

import com.cramsan.hirsh.network.ApiError
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FormErrorsTest {

    private enum class Field { A, B, C }

    @Test
    fun `failedChecks keeps only the failures, in the order given`() {
        val failed = failedChecks(Field.C to "c", Field.B to null, Field.A to "a")

        assertEquals(listOf(Field.C, Field.A), failed.keys.toList())
    }

    @Test
    fun `refused points at the first failure and counts every attempt`() {
        val once = FormErrors<Field>().refused(mapOf(Field.B to "b", Field.C to "c"))
        val twice = once.refused(mapOf(Field.B to "b"))

        assertEquals(Field.B, once.firstInvalid)
        assertEquals("Revisa los 2 campos marcados", once.summary)
        assertEquals("Revisa el campo marcado", twice.summary)
        assertEquals(listOf(1, 2), listOf(once.attempt, twice.attempt))
    }

    @Test
    fun `without drops only the edited field`() {
        val errors = FormErrors<Field>().refused(mapOf(Field.A to "a", Field.B to "b")).without(Field.A)

        assertNull(errors[Field.A])
        assertEquals("b", errors[Field.B])
        assertTrue(errors.without(Field.B).isEmpty)
        assertNull(errors.without(Field.B).summary)
    }

    @Test
    fun `backend field errors are matched by name and never show the backend's own text`() {
        val rejection = ApiError.Validation(mapOf("phone" to "size must be between 0 and 20", "address" to "too long"))

        assertEquals(mapOf(Field.A to SERVER_REJECTED_VALUE), rejection.toFieldErrors(mapOf("phone" to Field.A, "email" to Field.B)))
    }
}
