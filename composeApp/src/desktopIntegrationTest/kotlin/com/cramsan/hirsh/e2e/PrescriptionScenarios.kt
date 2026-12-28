package com.cramsan.hirsh.e2e

import com.cramsan.cmpbridge.HierarchyNode
import com.cramsan.cmpbridge.find
import com.cramsan.hirsh.e2e.ScreenSize.PHONE
import com.cramsan.hirsh.e2e.ScreenSize.TABLET
import com.cramsan.hirsh.e2e.StaffRole.ATTENDING_PHYSICIAN
import com.cramsan.hirsh.model.AllergyType
import com.cramsan.hirsh.model.RouteOfAdministration
import com.cramsan.hirsh.model.Severity
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private const val ALLERGIES = "evo_new_rx_allergies"
private const val NOT_READ_AGAIN = "No se pudieron volver a leer las alergias"

/** Section 4.7 of `docs/user-journeys.md`. */
abstract class PrescriptionScenarios(app: AppUnderTest) : LiveScenarios(app) {

    /** RX-3, RX-5, RX-6 and RX-7 */
    @Test
    fun whatIsPrescribedIsShownAsItWasWritten() {
        val stay = ServerFixtures.stay()
        openNewNote(stay.patient)
        writeRequiredFields()

        driver.clickTag("evo_new_rx_add_button")
        driver.type("evo_new_rx_drug_field_0", "Zzz no existe")
        driver.waitUntil { it.containsText("Sin resultados en el formulario") }

        chooseDrug(0, "Sertralina", "Tableta")
        assertRoute(0, "Oral (VO)")
        driver.clickTag("evo_new_rx_drug_clear_0")
        chooseDrug(0, "Haloperidol", "Ampolla")
        assertRoute(0, "Intramuscular (IM)")
        driver.type("evo_new_rx_dose_0", "5 mg")
        driver.type("evo_new_rx_frequency_0", "Cada 8 h")
        driver.type("evo_new_rx_duration_0", "3 dias")
        driver.type("evo_new_rx_instructions_0", "Aplicar en el gluteo")

        driver.clickTag("evo_new_rx_add_button")
        chooseDrug(1, "Paracetamol", "Tableta")
        driver.type("evo_new_rx_dose_1", "500 mg")
        driver.clickTag("evo_new_rx_add_button")
        chooseDrug(2, "Clonazepam", "Tableta")
        driver.type("evo_new_rx_dose_2", "0.5 mg")
        driver.type("evo_new_rx_frequency_2", "Cada 24 h")
        driver.selectOption("evo_new_rx_route_2", RouteOfAdministration.SL.ordinal)
        driver.clickTag("evo_new_rx_remove_1")
        driver.waitUntil { !it.containsTag("evo_new_rx_row_2") }
        driver.clickTag("evo_new_save_button")
        driver.waitForTag("evo_view_print_button")

        val lines = "Haloperidol 5 mg/mL · Ampolla — 5 mg — Cada 8 h — IM — 3 dias — Aplicar en el gluteo\n" +
            "Clonazepam 2 mg · Tableta — 0.5 mg — Cada 24 h — SL"
        assertTrue(driver.getHierarchy().showsInARow("PRESCRIPCION", lines), driver.getHierarchy().leafTexts().toString())

        val treatments = listOf(
            arrayOf("Haloperidol 5 mg/mL · Ampolla", "5 mg · Cada 8 h · IM"),
            arrayOf("Clonazepam 2 mg · Tableta", "0.5 mg · Cada 24 h · SL"),
        )
        driver.clickTag("encounter_close_button")
        driver.waitForTag("hosp_new_evolucion_button")
        driver.waitUntil(timeoutMs = 15_000) { page -> treatments.all { page.showsInARow(*it) } }

        driver.openRecord(stay.patient)
        driver.waitUntil(timeoutMs = 15_000) { page -> treatments.all { page.showsInARow(*it) } }
        assertTrue(driver.getHierarchy().containsText("2 medicamentos"))
    }

    /** RX-8 */
    @Test
    fun changingTheDrugAsksForItsDoseAgain() {
        val stay = ServerFixtures.stay()
        openNewNote(stay.patient)
        writeRequiredFields()
        driver.clickTag("evo_new_rx_add_button")
        // Written before the drug is chosen, it can only be meant for that one.
        driver.type("evo_new_rx_dose_0", "50 mg")
        chooseDrug(0, "Sertralina", "Tableta")
        assertEquals("50 mg", driver.valueOf("evo_new_rx_dose_0"))
        val kept = mapOf("frequency" to "Cada 24 h", "duration" to "30 dias", "instructions" to "Con el desayuno")
        kept.forEach { (field, text) -> driver.type("evo_new_rx_${field}_0", text) }

        driver.clickTag("evo_new_rx_drug_clear_0")
        chooseDrug(0, "Haloperidol", "Ampolla")
        assertEquals("", driver.valueOf("evo_new_rx_dose_0").orEmpty(), "50 mg of haloperidol would be dangerous")
        kept.forEach { (field, text) -> assertEquals(text, driver.valueOf("evo_new_rx_${field}_0"), field) }

        driver.clickTag("evo_new_save_button")
        driver.waitForTag("form_error_summary")
        assertEquals(emptyList(), ServerFixtures.notes(stay), "it can't be saved without a dose")

        driver.type("evo_new_rx_dose_0", "5 mg")
        driver.clickTag("evo_new_save_button")
        driver.waitForTag("evo_view_print_button")
        val saved = ServerFixtures.notes(stay).single().prescripciones.single()
        assertTrue(saved.drugName.startsWith("Haloperidol"), saved.drugName)
        assertEquals(listOf("5 mg", "Cada 24 h", "30 dias", "Con el desayuno"), with(saved) { listOf(dose, frequency, duration, instructions) })
    }

    /** RX-4 */
    @Test
    fun aDrugThePatientIsAllergicToIsWarnedAboutBeforeSaving() {
        val stay = ServerFixtures.stay()
        ServerFixtures.allergy(stay.patient, "ACIDO VALPROICO")
        ServerFixtures.allergy(stay.patient, "haloperidól")
        ServerFixtures.allergy(stay.patient, "Paracetamol", AllergyType.FOOD)
        openNewNote(stay.patient)
        driver.clickTag("evo_new_rx_add_button")

        chooseDrug(0, "valproico", "Tableta")
        driver.waitForTag("evo_new_rx_allergy_0")
        assertTrue(driver.getHierarchy().containsText("Alergia registrada: ACIDO VALPROICO"))

        driver.clickTag("evo_new_rx_drug_clear_0")
        driver.waitUntil { !it.containsTag("evo_new_rx_allergy_0") }
        chooseDrug(0, "Sertralina", "Tableta")
        assertFalse(driver.getHierarchy().containsTag("evo_new_rx_allergy_0"), "another drug has nothing to warn about")

        driver.clickTag("evo_new_rx_add_button")
        chooseDrug(1, "HALOPERIDOL", "Ampolla")
        driver.waitForTag("evo_new_rx_allergy_1")
        assertTrue(driver.getHierarchy().containsText("Alergia registrada: haloperidól"))
        assertFalse(driver.getHierarchy().containsTag("evo_new_rx_allergy_0"), "only the drug itself is marked")
        assertEquals(emptyList(), ServerFixtures.notes(stay), "it must warn before anything is saved")
    }

    /** RX-9 */
    @Test
    fun theRecordedAllergiesAreShownWhilePrescribing() {
        val stay = ServerFixtures.stay()
        ServerFixtures.allergy(stay.patient, "Penicilina", severity = Severity.SEVERE)
        ServerFixtures.allergy(stay.patient, "Mariscos", AllergyType.FOOD)
        openNewNote(stay.patient)

        // They are read again once a drug is added. If that fails, what was read is kept and may be missing some.
        ServerConnection.cut()
        driver.clickTag("evo_new_rx_add_button")
        driver.waitUntil { it.containsText(NOT_READ_AGAIN) }
        assertEquals(listOf("Penicilina", "Mariscos"), driver.getHierarchy().allergiesShown())
        listOf("Severa", "Sin graduar", "La app solo compara nombres").forEach {
            assertTrue(driver.getHierarchy().find(ALLERGIES)!!.containsText(it), "$it must be shown")
        }

        ServerConnection.connect()
        ServerFixtures.allergy(stay.patient, "Polen", AllergyType.ENVIRONMENTAL, Severity.MILD)
        chooseDrug(0, "Paracetamol", "Tableta")
        driver.waitUntil { it.allergiesShown() == listOf("Penicilina", "Mariscos", "Polen") }
        assertFalse(driver.getHierarchy().containsText(NOT_READ_AGAIN), "they have been read again")
        assertFalse(driver.getHierarchy().containsTag("evo_new_rx_allergy_0"), "no name matches")

        // The list can be out of sight by the second drug, so its search repeats the names.
        driver.clickTag("evo_new_rx_add_button")
        driver.waitForTag("evo_new_rx_drug_field_1")
        driver.waitForTag("evo_new_rx_allergy_reminder_1")
        assertTrue(driver.getHierarchy().find("evo_new_rx_allergy_reminder_1")!!.containsText("Penicilina (Severa), Mariscos, Polen (Leve)"))
        ServerFixtures.allergy(stay.patient, "Haloperidol", severity = Severity.SEVERE)
        chooseDrug(1, "Haloperidol", "Ampolla")
        driver.waitForTag("evo_new_rx_allergy_1")
        assertEquals(listOf("Haloperidol", "Penicilina", "Mariscos", "Polen"), driver.getHierarchy().allergiesShown())
    }

    /** RX-9 */
    @Test
    fun aPatientWithoutRecordedAllergiesIsNotSaidToHaveNone() {
        val stay = ServerFixtures.stay()
        openNewNote(stay.patient)
        driver.waitForTag(ALLERGIES)
        val none = "Ninguna registrada. Eso no confirma que el paciente no tenga alergias."
        assertTrue(driver.getHierarchy().find(ALLERGIES)!!.containsText(none))

        // Recorded by someone else once the page was open.
        ServerFixtures.allergy(stay.patient, "Penicilina")
        driver.clickTag("evo_new_rx_add_button")
        driver.waitUntil { it.allergiesShown() == listOf("Penicilina") }
        assertFalse(driver.getHierarchy().containsText(none))
    }

    /** FAIL-6 */
    @Test
    fun aSearchThatCannotReachTheServerSaysSoAndCanBeRepeated() {
        val stay = ServerFixtures.stay()
        driver.login(ServerFixtures.account(ATTENDING_PHYSICIAN, canSign = true))
        driver.openOnlyStay(stay.patient)

        driver.clickTag("hosp_discharge_button")
        assertFailedSearchCanBeRepeated("discharge_diagnosis_field", "F32", option = "discharge_diagnosis_option_0")
        driver.clickTag("discharge_cancel_button")
        driver.clickTag("leave_confirm_button")

        driver.clickTag("hosp_new_evolucion_button")
        driver.clickTag("evo_new_rx_add_button")
        assertFailedSearchCanBeRepeated("evo_new_rx_drug_field_0", "Sertralina", option = "evo_new_rx_drug_option_0_0")
        driver.clickTag("evo_new_rx_drug_option_0_0")
        driver.waitForTag("evo_new_rx_drug_selected_0")
    }

    private fun assertFailedSearchCanBeRepeated(field: String, text: String, option: String) {
        driver.waitForTag(field)
        ServerConnection.cut()
        driver.type(field, text)
        assertSearchFailed()
        driver.clickTag("load_error_retry_button")
        assertSearchFailed()

        ServerConnection.connect()
        driver.clickTag("load_error_retry_button")
        driver.waitForTag(option)
        assertFalse(driver.getHierarchy().containsTag("load_error"), "the search worked in the end")
        assertEquals(text, driver.valueOf(field))
    }

    private fun assertSearchFailed() {
        driver.waitUntil { it.containsTag("load_error_retry_button") || it.containsText("Sin resultados") }
        assertFalse(driver.getHierarchy().containsText("Sin resultados"), "nobody has looked for it")
        assertTrue(driver.getHierarchy().containsText("No se pudo conectar con el servidor"))
    }

    private fun HierarchyNode.allergiesShown(): List<String> {
        val texts = find(ALLERGIES)?.leafTexts().orEmpty()
        return texts.filter { it in setOf("Penicilina", "Mariscos", "Polen", "Haloperidol") }
    }

    private fun openNewNote(patient: PatientOnServer) {
        driver.login(ServerFixtures.account(ATTENDING_PHYSICIAN, canSign = true))
        driver.openOnlyStay(patient)
        driver.clickTag("hosp_new_evolucion_button")
        driver.waitForTag("evo_new_subjective_field")
    }

    private fun writeRequiredFields() {
        driver.type("evo_new_subjective_field", "Inicia tratamiento.")
        driver.type("evo_new_objective_field", "Afecto aplanado.")
        driver.type("evo_new_dx_descripcion_0", "Episodio depresivo")
        driver.selectOption("evo_new_pronostico_field", 0)
        driver.selectOption("evo_new_resultado_field", 0)
    }

    /** Searches for [name] and picks its presentation as [form]. */
    private fun chooseDrug(row: Int, name: String, form: String) {
        val options = "evo_new_rx_drug_option_${row}_"
        driver.type("evo_new_rx_drug_field_$row", name)
        driver.waitUntil { it.tagOfNodeContaining(form, options) != null }
        driver.clickTag(checkNotNull(driver.getHierarchy().tagOfNodeContaining(form, options)))
        driver.waitForTag("evo_new_rx_drug_selected_$row")
    }

    private fun assertRoute(row: Int, label: String) =
        driver.waitUntil(timeoutMs = 3_000) { page -> page.tagOfNodeContaining(label, "evo_new_rx_route_$row") != null }
}

class DesktopPrescriptionsTest : PrescriptionScenarios(DesktopApp())

class DesktopTabletPrescriptionsTest : PrescriptionScenarios(DesktopApp(TABLET))

class DesktopPhonePrescriptionsTest : PrescriptionScenarios(DesktopApp(PHONE))

class WebPrescriptionsTest : PrescriptionScenarios(WebApp())

class WebTabletPrescriptionsTest : PrescriptionScenarios(WebApp(TABLET))

class WebPhonePrescriptionsTest : PrescriptionScenarios(WebApp(PHONE))
