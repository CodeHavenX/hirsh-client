package com.cramsan.hirsh.model

import kotlin.test.Test
import kotlin.test.assertEquals

class VitalSignTest {

    private fun shown(vitals: Vitals) = VitalSign.entries.map { it.shownIn(vitals) }

    @Test
    fun `each sign is shown with its unit`() {
        assertEquals(
            listOf("118/76 mmHg", "72 lpm", "16 rpm", "36.8 °C", "97%", "21%"),
            shown(Vitals(pa = "118/76", fc = "72", fr = "16", temp = "36.8", satO2 = "97", fio2 = "21")),
        )
    }

    @Test
    fun `a sign that was not taken has neither value nor unit`() {
        assertEquals(List(6) { null }, shown(Vitals(pa = "", fc = " ", fr = "—", temp = "-", satO2 = "", fio2 = "")))
        assertEquals("0 lpm", VitalSign.FC.shownIn(Vitals(pa = "", fc = "0", fr = "", temp = "", satO2 = "", fio2 = "")), "a zero that was typed")
    }

    @Test
    fun `a unit typed with the value is not repeated`() {
        assertEquals(
            listOf("118/76 mmHg", "72lpm", "16 RPM", "36.8°C", "97 %", "21%"),
            shown(Vitals(pa = "118/76 mmHg", fc = "72lpm ", fr = "16 RPM", temp = "36.8°C", satO2 = "97 %", fio2 = "21%")),
        )
    }
}
