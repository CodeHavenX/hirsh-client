package com.cramsan.hirsh.model

import kotlin.test.Test
import kotlin.test.assertEquals

class AllergyTest {

    @Test
    fun `severe allergies come first, and an ungraded one before the mild ones`() {
        val recorded = listOf(Severity.MILD, null, Severity.SEVERE, Severity.MODERATE, Severity.SEVERE).mapIndexed { index, severity ->
            Allergy(id = "$index", AllergyType.OTHER, "Alergia $index", severity)
        }

        assertEquals(listOf("2", "4", "3", "1", "0"), recorded.bySeverity().map { it.id })
    }
}
