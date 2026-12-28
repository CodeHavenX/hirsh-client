package com.cramsan.hirsh.e2e

import com.cramsan.cmpbridge.find
import com.cramsan.hirsh.e2e.ScreenSize.PHONE
import com.cramsan.hirsh.e2e.ScreenSize.TABLET
import com.cramsan.hirsh.e2e.StaffRole.ATTENDING_PHYSICIAN
import com.cramsan.hirsh.model.DiagnosticoCie10
import com.cramsan.hirsh.model.Examen
import com.cramsan.hirsh.model.Vitals
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private val EXAM_LABELS = setOf("Tipo", "Examen", "Resultado", "Unidad", "Valor referencial", "Fecha")

/** Section 4.6 of `docs/user-journeys.md`. */
abstract class NoteScenarios(app: AppUnderTest) : LiveScenarios(app) {

    /** NOTE-3, NOTE-4, NOTE-5 and NOTE-6 */
    @Test
    fun everyPartOfANoteIsSavedAndShown() {
        val stay = ServerFixtures.stay()
        openNewNote(stay)
        val texts = mapOf(
            "subjective" to "Refiere insomnio de conciliación.",
            "objective" to "Afecto aplanado.",
            "assessment" to "Mejoría parcial.\nSin ideas de muerte.",
            "plan" to "Control en 48 h.",
            "rx" to "Dieta blanda.",
        )
        texts.forEach { (field, text) -> driver.type("evo_new_${field}_field", text) }
        val vitals = mapOf("pa" to "118/76", "fc" to "72", "fr" to "16", "temp" to "36.8", "sato2" to "97", "fio2" to "21")
        vitals.forEach { (field, value) -> driver.type("evo_new_vital_${field}_field", value) }

        writeDiagnosis(0, "F32.2", "Episodio depresivo grave")
        driver.clickTag("evo_new_dx_add_button")
        writeDiagnosis(1, "F20.0", "Diagnostico equivocado")
        driver.clickTag("evo_new_dx_add_button")
        writeDiagnosis(2, "F41.1", "Ansiedad generalizada")
        driver.clickTag("evo_new_dx_remove_1")
        driver.waitUntil { !it.containsTag("evo_new_dx_codigo_2") }
        assertEquals("F41.1", driver.valueOf("evo_new_dx_codigo_1"))
        driver.selectOption("evo_new_pronostico_field", 1)
        driver.selectOption("evo_new_resultado_field", 2)

        driver.clickTag("evo_new_tab_examenes")
        writeExam(0, Examen("Laboratorio", "Hemoglobina", "11.2", "g/dL", "12.0 - 15.5", "05/11/2026"))
        driver.clickTag("evo_new_exam_add_button")
        writeExam(1, Examen("Laboratorio", "Examen equivocado", "1", "mg", "2", "01/01/2026"))
        driver.clickTag("evo_new_exam_add_button")
        writeExam(2, Examen("Laboratorio", "Litio", "0.8", "mEq/L", "0.6 - 1.2", "11/05/2026"))
        driver.clickTag("evo_new_exam_remove_1")
        driver.waitUntil { !it.containsTag("evo_new_exam_nombre_2") }
        driver.type("evo_new_examenes_obs_field", "Anemia leve.\nRepetir en 1 mes.")
        driver.clickTag("evo_new_save_button")
        driver.waitForTag("evo_view_print_button")

        val note = driver.getHierarchy()
        listOf("SUBJETIVO", "OBJETIVO", "ANALISIS", "PLAN").zip(texts.values).forEach { (label, text) ->
            assertTrue(note.leafTexts().windowed(2).any { (a, b) -> a.equals(label, ignoreCase = true) && b == text }, "$label: ${note.leafTexts()}")
        }
        assertTrue(note.leafTexts().contains("Episodio depresivo grave (F32.2)\nAnsiedad generalizada (F41.1)"), note.leafTexts().toString())
        assertTrue(note.showsInARow("PRESCRIPCION", "Dieta blanda."))
        assertTrue(note.showsInARow("Pronostico", "Favorable"))
        assertTrue(note.showsInARow("Evolucion", "Desfavorable"))
        val shown = mapOf("PA" to "118/76 mmHg", "FC" to "72 lpm", "FR" to "16 rpm", "T°" to "36.8 °C", "SatO2" to "97%", "FiO2" to "21%")
        shown.forEach { (label, value) -> assertTrue(note.showsInARow(label, value), "$label must be $value: ${note.leafTexts()}") }

        val exams = listOf(
            Examen("Laboratorio", "Hemoglobina", "11.2", "g/dL", "12.0 - 15.5", "05/11/2026"),
            Examen("Laboratorio", "Litio", "0.8", "mEq/L", "0.6 - 1.2", "11/05/2026"),
        )
        driver.clickTag("evo_tab_examenes")
        driver.waitUntil { it.containsText("Hemoglobina") }
        val examTab = driver.getHierarchy()
        // On a phone every value has its label beside it, instead of over the column.
        val cells = examTab.leafTexts().filterNot { it in EXAM_LABELS }
        exams.forEach {
            val row = listOf(it.tipo, it.nombre, it.resultado, it.unidad, it.referencia, it.fecha)
            assertTrue(cells.windowed(row.size).contains(row), "$row is not in $cells")
        }
        assertFalse(examTab.containsText("equivocado"))
        assertTrue(examTab.leafTexts().contains("Anemia leve.\nRepetir en 1 mes."))

        driver.clickTag("evo_view_print_button")
        driver.waitForTag("print_back_button")
        assertTrue(driver.getHierarchy().containsText("Laboratorio: Litio — 0.8 mEq/L (ref: 0.6 - 1.2) · 11/05/2026"))
        val printed = driver.getHierarchy()
        shown.forEach { (label, value) -> assertTrue(printed.leafTexts().contains("$label: $value"), "$label must be printed: ${printed.leafTexts()}") }

        val saved = ServerFixtures.notes(stay).single()
        assertEquals(texts.values.toList(), with(saved) { listOf(subjective, objective, assessment, plan, rx) })
        assertEquals(Vitals("118/76", "72", "16", "36.8", "97", "21"), saved.vitals)
        assertEquals(
            listOf(DiagnosticoCie10("F32.2", "Episodio depresivo grave"), DiagnosticoCie10("F41.1", "Ansiedad generalizada")),
            saved.diagnosticos,
        )
        assertEquals(exams, saved.examenes)
        assertEquals("Anemia leve.\nRepetir en 1 mes.", saved.examenesObs)
    }

    /** NOTE-11 */
    @Test
    fun vitalSignsThatWereNotTakenHaveNeitherValueNorUnit() {
        val stay = ServerFixtures.stay()
        openNewNote(stay)
        driver.type("evo_new_subjective_field", "Sin molestias.")
        driver.type("evo_new_objective_field", "Sin cambios.")
        driver.type("evo_new_vital_fc_field", "72")
        writeDiagnosis(0, "", "Episodio depresivo")
        driver.selectOption("evo_new_pronostico_field", 0)
        driver.selectOption("evo_new_resultado_field", 0)
        driver.clickTag("evo_new_save_button")
        driver.waitForTag("evo_view_print_button")
        val note = driver.getHierarchy()
        assertTrue(note.showsInARow("FC", "72 lpm"), note.leafTexts().toString())
        listOf("PA", "FR", "T°", "SatO2", "FiO2").forEach { assertTrue(note.showsInARow(it, "—"), "$it was not taken: ${note.leafTexts()}") }

        driver.clickTag("evo_view_print_button")
        driver.waitForTag("print_back_button")
        val printed = driver.getHierarchy().find("printable_vitals")?.leafTexts()
        assertEquals(listOf("FC: 72 lpm"), printed)
    }

    /** NOTE-6: a result can't be told from another without the exam's name, but it must not be dropped in silence. */
    @Test
    fun anExamWithoutANameIsAskedAbout() {
        val stay = ServerFixtures.stay()
        openNewNote(stay)
        driver.type("evo_new_subjective_field", "Trae un resultado.")
        driver.type("evo_new_objective_field", "Sin cambios.")
        writeDiagnosis(0, "", "Episodio depresivo")
        driver.selectOption("evo_new_pronostico_field", 0)
        driver.selectOption("evo_new_resultado_field", 0)
        driver.clickTag("evo_new_tab_examenes")
        driver.type("evo_new_exam_resultado_0", "11.2")
        driver.clickTag("evo_new_tab_evolucion")
        driver.clickTag("evo_new_save_button")
        driver.waitForTag("form_error_summary")
        driver.waitForTag("evo_new_exam_nombre_0")

        driver.type("evo_new_exam_nombre_0", "Hemoglobina")
        driver.clickTag("evo_new_save_button")
        driver.waitForTag("evo_view_print_button")
        assertEquals(listOf("Hemoglobina" to "11.2"), ServerFixtures.notes(stay).single().examenes.map { it.nombre to it.resultado })
    }

    private fun openNewNote(stay: StayOnServer) {
        driver.login(ServerFixtures.account(ATTENDING_PHYSICIAN, canSign = true))
        driver.openOnlyStay(stay.patient)
        driver.clickTag("hosp_new_evolucion_button")
        driver.waitForTag("evo_new_subjective_field")
    }

    private fun writeDiagnosis(row: Int, code: String, description: String) {
        if (code.isNotEmpty()) driver.type("evo_new_dx_codigo_$row", code)
        driver.type("evo_new_dx_descripcion_$row", description)
    }

    private fun writeExam(row: Int, exam: Examen) {
        driver.type("evo_new_exam_nombre_$row", exam.nombre)
        driver.type("evo_new_exam_resultado_$row", exam.resultado)
        driver.type("evo_new_exam_unidad_$row", exam.unidad)
        driver.type("evo_new_exam_referencia_$row", exam.referencia)
        driver.type("evo_new_exam_fecha_$row", exam.fecha)
    }
}

class DesktopNotesTest : NoteScenarios(DesktopApp())

class DesktopTabletNotesTest : NoteScenarios(DesktopApp(TABLET))

class DesktopPhoneNotesTest : NoteScenarios(DesktopApp(PHONE))

class WebNotesTest : NoteScenarios(WebApp())

class WebTabletNotesTest : NoteScenarios(WebApp(TABLET))

class WebPhoneNotesTest : NoteScenarios(WebApp(PHONE))
