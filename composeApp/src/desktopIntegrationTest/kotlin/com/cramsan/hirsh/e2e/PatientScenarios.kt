package com.cramsan.hirsh.e2e

import com.cramsan.cmpbridge.find
import com.cramsan.hirsh.e2e.ScreenSize.PHONE
import com.cramsan.hirsh.e2e.ScreenSize.TABLET
import com.cramsan.hirsh.model.Severity
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private const val PAGE = "screen_scroll_container"
private const val STAY_BUTTON = "leave_cancel_button"
private const val LEAVE_BUTTON = "leave_confirm_button"
private const val HALF_TYPED = "A medio escribir"
private const val INCOMPLETE = "Pueden faltar pacientes"

/** Section 4.3 of `docs/user-journeys.md`, and leaving its forms half filled (EXIT-11). */
abstract class PatientScenarios(app: AppUnderTest) : LiveScenarios(app) {

    /** EXIT-11, for registering a patient */
    @Test
    fun leavingAHalfFilledRegistrationAsksFirst() {
        openRegistration()
        driver.type("register_last_name_field", HALF_TYPED)
        assertStays("nav_patients", "register_last_name_field")
        assertStays("register_cancel_button", "register_last_name_field")
        driver.clickTag("register_cancel_button")
        driver.clickTag(LEAVE_BUTTON)
        driver.waitForTag("patient_search_field")
    }

    /** EXIT-11: an allergy is typed in a form of its own, and kept on the page until the patient is registered. */
    @Test
    fun leavingARegistrationWithOnlyAnAllergyAsksFirst() {
        openRegistration()
        driver.clickTag("allergy_add_button")
        driver.type("allergy_description_field", HALF_TYPED)
        assertStays("nav_patients", "allergy_description_field")

        driver.selectOption("allergy_type_field", 0)
        driver.clickTag("allergy_save_button")
        driver.waitUntil { !it.containsTag("allergy_form") }
        driver.clickTag("nav_patients")
        driver.clickTag(STAY_BUTTON)
        driver.waitUntil { !it.containsTag(STAY_BUTTON) }

        driver.clickTag("allergy_delete_0")
        driver.clickTag("allergy_confirm_delete_0")
        driver.waitForTag("allergy_list_empty")
        // Nothing is left to lose.
        driver.clickTag("nav_patients")
        driver.waitForTag("patient_search_field")
    }

    /** EXIT-11: opening the patient who may be the same one closes the registration. */
    @Test
    fun openingAPossibleDuplicateAsksFirst() {
        val existing = ServerFixtures.patient()
        openRegistration()
        driver.type("register_dni_field", existing.documentNumber)
        driver.clickTag("register_phone_field")
        assertStays("register_duplicate_view_existing_link", "register_dni_field", existing.documentNumber)
        driver.clickTag("register_duplicate_view_existing_link")
        driver.clickTag(LEAVE_BUTTON)
        driver.waitForTag("record_edit_button")
        driver.waitUntil { it.containsText(existing.fullName) }
    }

    /** PAT-7: the loaded list doesn't have them, as it can miss some patients (hirsh #26). */
    @Test
    fun aPossibleDuplicateMissingFromTheLoadedListIsFound() {
        openRegistration()
        val lastName = "Repetido${System.nanoTime()}"
        val existing = ServerFixtures.patient(lastName)
        listOf(
            Triple("register_last_name_field", lastName, "register_first_name_field"),
            Triple("register_mrn_field", existing.medicalRecordNumber, "register_first_name_field"),
            Triple("register_dni_field", existing.documentNumber, "register_phone_field"),
        ).forEach { (field, value, next) ->
            driver.type(field, value)
            driver.clickTag(next)
            driver.waitForTag("register_duplicate_view_existing_link")

            driver.type(field, "Otro${System.nanoTime()}")
            driver.clickTag(next)
            driver.waitUntil { !it.containsTag("register_duplicate_view_existing_link") }
        }

        driver.type("register_dni_field", existing.documentNumber)
        driver.clickTag("register_phone_field")
        driver.clickTag("register_duplicate_view_existing_link")
        driver.clickTag(LEAVE_BUTTON)
        driver.waitForTag("record_edit_button")
        driver.waitUntil { it.containsText(existing.fullName) }
    }

    /** EXIT-11, for editing a patient */
    @Test
    fun leavingAHalfFilledEditAsksFirst() {
        val patient = ServerFixtures.patient()
        openEdit(patient)
        driver.type("edit_last_name_field", HALF_TYPED)
        assertStays("nav_patients", "edit_last_name_field")
        assertStays("edit_cancel_button", "edit_last_name_field")
        driver.clickTag("edit_cancel_button")
        driver.clickTag(LEAVE_BUTTON)
        driver.waitUntil { it.containsTag("record_edit_button") && it.containsText(patient.fullName) }
        assertFalse(driver.getHierarchy().containsText(HALF_TYPED))
    }

    /** EXIT-11: only what would be lost counts, so not a value typed back as it was, nor an allergy, which is saved at once. */
    @Test
    fun leavingAnEditWithNothingToLoseDoesNotAsk() {
        val patient = ServerFixtures.patient()
        openEdit(patient)
        driver.type("edit_phone_field", "555-9999")
        driver.type("edit_phone_field", "555-0100")
        driver.clickTag("allergy_add_button")
        driver.type("allergy_description_field", HALF_TYPED)
        assertStays("nav_patients", "allergy_description_field")

        driver.selectOption("allergy_type_field", 0)
        driver.clickTag("allergy_save_button")
        driver.waitUntil { !it.containsTag("allergy_form") }
        driver.clickTag("nav_patients")
        driver.waitForTag("patient_search_field")
    }

    /** PAT-3 */
    @Test
    fun aSearchWithoutResultsSaysSo() {
        val patient = ServerFixtures.patient()
        driver.loginAsAdmin()
        driver.type("patient_search_field", "Nadie${System.nanoTime()}")
        driver.waitUntil(timeoutMs = 15_000) { it.containsText("Ningun paciente coincide") }
        assertEquals(emptyList(), driver.getHierarchy().tagsWithPrefix("patient_row_"))

        driver.type("patient_search_field", patient.medicalRecordNumber)
        driver.waitUntil(timeoutMs = 15_000) { it.tagsWithPrefix("patient_row_") == listOf("patient_row_${patient.id}") }
        assertFalse(driver.getHierarchy().containsText("Ningun paciente coincide"))
    }

    /** FAIL-7: who is missing could be registered twice. */
    @Test
    fun aSearchThatOnlyReachesTheLoadedListSaysItMayBeIncomplete() {
        val lastName = "Parcial${System.nanoTime()}"
        val loaded = ServerFixtures.patient(lastName)
        driver.loginAsAdmin()
        driver.type("patient_search_field", lastName)
        driver.waitUntil(timeoutMs = 15_000) { it.tagsWithPrefix("patient_row_") == listOf("patient_row_${loaded.id}") }
        assertFalse(driver.getHierarchy().containsText(INCOMPLETE))

        val missing = ServerFixtures.patient(lastName)
        ServerConnection.cut()
        driver.type("patient_search_field", lastName.dropLast(1))
        assertIncomplete(loaded)
        driver.clickTag("load_error_retry_button")
        assertIncomplete(loaded)

        ServerConnection.connect()
        driver.clickTag("load_error_retry_button")
        driver.waitUntil(timeoutMs = 15_000) {
            it.tagsWithPrefix("patient_row_").toSet() == setOf("patient_row_${loaded.id}", "patient_row_${missing.id}")
        }
        assertFalse(driver.getHierarchy().containsText(INCOMPLETE))
    }

    private fun assertIncomplete(loaded: PatientOnServer) {
        driver.waitUntil(timeoutMs = 15_000) { it.containsText(INCOMPLETE) }
        val page = driver.getHierarchy()
        assertTrue(page.containsText("No se pudo conectar con el servidor"))
        assertEquals(listOf("patient_row_${loaded.id}"), page.tagsWithPrefix("patient_row_"))
    }

    /** PAT-8 */
    @Test
    fun aNumberAlreadyInUseIsExplained() {
        val existing = ServerFixtures.patient()
        val number = System.nanoTime().toString().takeLast(8)
        openRegistration()
        driver.type("register_mrn_field", existing.medicalRecordNumber)
        driver.type("register_first_name_field", "Repetido$number")
        driver.type("register_last_name_field", "E2E")
        driver.type("register_dni_field", number)
        driver.type("register_dob_field", "01/01/1990")
        driver.type("register_phone_field", "555-0100")
        driver.selectOption("register_sex_field", 0)
        driver.clickTag("register_submit_button")
        assertExplainsDuplicate("Ya existe un paciente con este N° de historia clinica")

        driver.type("register_mrn_field", "HC-E2E-$number")
        driver.type("register_dni_field", existing.documentNumber)
        driver.clickTag("register_submit_button")
        assertExplainsDuplicate("Ya existe un paciente con este DNI")

        // Nothing else has to be typed again.
        driver.type("register_dni_field", number)
        driver.clickTag("register_submit_button")
        driver.waitForTag("record_edit_button")
        driver.waitUntil { !it.containsTag("register_mrn_field") && it.containsText("Repetido$number") }
        assertTrue(driver.getHierarchy().containsText("HC-E2E-$number"))
    }

    /** PAT-10 */
    @Test
    fun editingTheNameAndBloodTypeSavesThem() {
        val patient = ServerFixtures.patient()
        val lastName = "Editado${System.nanoTime().toString().takeLast(8)}"
        openEdit(patient)
        driver.type("edit_first_name_field", "Maria Jose")
        driver.type("edit_last_name_field", lastName)
        driver.selectOption("edit_blood_type_field", "AB+")
        driver.clickTag("edit_save_button")
        driver.waitUntil { it.containsTag("record_edit_button") && !it.containsTag("edit_last_name_field") }

        // Found under the new name, and read from the server again.
        driver.clickTag("nav_patients")
        driver.type("patient_search_field", lastName)
        driver.waitUntil(timeoutMs = 15_000) { it.tagsWithPrefix("patient_row_") == listOf("patient_row_${patient.id}") }
        driver.clickTag("patient_row_${patient.id}")
        driver.waitUntil { it.containsText("Maria Jose $lastName") && "AB+" in it.allTexts() }
    }

    /** PAT-17 */
    @Test
    fun savingAnEditLeavesWhatSomeoneElseChanged() {
        val patient = ServerFixtures.patient()
        openEdit(patient)
        ServerFixtures.changePatient(patient, "phone" to "555-0199", "bloodType" to "AB+")
        driver.type("edit_first_name_field", "Maria Jose")
        driver.type("edit_second_last_name_field", "")
        saveEdit()
        driver.waitUntil { it.containsText("Maria Jose E2E") && it.containsText("555-0199") }
        with(ServerFixtures.patientNow(patient)) {
            assertEquals(listOf("Maria Jose", "E2E", "", "555-0199", "AB+"), listOf(firstName, lastName, secondLastName, phone, bloodType))
        }

        // The other way round. A phone can be changed but not left empty.
        driver.clickTag("record_edit_button")
        driver.waitForTag("edit_phone_field")
        ServerFixtures.changePatient(patient, "secondLastName" to "Vega")
        driver.type("edit_phone_field", "")
        driver.clickTag("edit_save_button")
        driver.waitUntil { it.containsText("Completa este campo") }
        driver.type("edit_phone_field", "555-0123")
        saveEdit()
        with(ServerFixtures.patientNow(patient)) {
            assertEquals(listOf("Maria Jose", "Vega", "555-0123", "AB+"), listOf(firstName, secondLastName, phone, bloodType))
        }
    }

    /** PAT-18 */
    @Test
    fun savingAnAllergyLeavesWhatSomeoneElseChangedOfIt() {
        val patient = ServerFixtures.patient()
        ServerFixtures.allergy(patient, "Penicilina", severity = Severity.MILD)
        openEdit(patient)
        driver.clickTag("allergy_edit_0")
        ServerFixtures.changeAllergy(patient, "severity" to "SEVERE")
        driver.type("allergy_observations_field", "Urticaria")
        saveAllergy()
        driver.waitUntil { it.find("allergy_row_0")?.containsText("Severa") == true }
        assertEquals(Severity.SEVERE to "Urticaria", allergyNow(patient))

        // The notes can be emptied on purpose.
        driver.clickTag("allergy_edit_0")
        driver.type("allergy_observations_field", "")
        saveAllergy()
        assertEquals(Severity.SEVERE to "", allergyNow(patient))

        driver.clickTag("allergy_edit_0")
        ServerFixtures.changeAllergy(patient, "observations" to "Nota de otra persona")
        driver.selectOption("allergy_severity_field", "Moderada")
        saveAllergy()
        assertEquals(Severity.MODERATE to "Nota de otra persona", allergyNow(patient))
    }

    private fun allergyNow(patient: PatientOnServer): Pair<Severity?, String> =
        ServerFixtures.patientNow(patient).allergies.single().let { it.severity to it.observations }

    private fun saveAllergy() {
        driver.clickTag("allergy_save_button")
        driver.waitUntil { !it.containsTag("allergy_form") }
    }

    private fun saveEdit() {
        driver.clickTag("edit_save_button")
        driver.waitUntil { it.containsTag("record_edit_button") && !it.containsTag("edit_last_name_field") }
    }

    /** PAT-14 */
    @Test
    fun aDischargedPatientCanBeAdmittedAgain() {
        val before = ServerFixtures.stay()
        ServerFixtures.discharge(before)
        ensureAdmissionCatalog()
        val bed = ServerFixtures.bed(ServerFixtures.emptyService())
        driver.loginAsAdmin()
        driver.openRecord(before.patient)
        driver.waitUntil { it.tagsWithPrefix("hosp_card_") == listOf("hosp_card_${before.id}") }

        driver.clickTag("record_new_hospitalization_button")
        driver.fillAdmission(bed)
        driver.clickTag("admision_submit_button")
        driver.waitForTag("hosp_open_hc_button")

        driver.openRecord(before.patient)
        driver.waitUntil { it.tagsWithPrefix("hosp_card_").size == 2 }
        val record = driver.getHierarchy()
        assertFalse(record.containsTag("record_new_hospitalization_button"))
        assertTrue(checkNotNull(record.find("hosp_card_${before.id}")).containsText("Alta"))
        val current = record.tagsWithPrefix("hosp_card_").single { it != "hosp_card_${before.id}" }
        assertTrue(checkNotNull(record.find(current)).containsText("Activa"))
    }

    private fun openRegistration() {
        driver.loginAsAdmin()
        driver.clickTag("patient_register_button")
        driver.waitForTag("register_mrn_field")
    }

    private fun openEdit(patient: PatientOnServer) {
        driver.loginAsAdmin()
        driver.openRecord(patient)
        driver.clickTag("record_edit_button")
        driver.waitForTag("edit_phone_field")
    }

    /** [leaveWith] must ask, and staying must keep what [field] has. */
    private fun assertStays(leaveWith: String, field: String, typed: String = HALF_TYPED) {
        driver.clickTag(leaveWith)
        driver.waitForTag(STAY_BUTTON, timeoutMs = 3_000)
        driver.clickTag(STAY_BUTTON)
        driver.waitUntil { !it.containsTag(STAY_BUTTON) }
        assertEquals(typed, driver.getHierarchy().find(field)?.text)
    }

    private fun assertExplainsDuplicate(message: String) {
        driver.waitUntil { it.containsText("Revisa el campo marcado") && it.containsText(message) }
        driver.waitForTag("register_duplicate_view_existing_link")
    }
}

class DesktopPatientsTest : PatientScenarios(DesktopApp())

class DesktopPhonePatientsTest : PatientScenarios(DesktopApp(PHONE))

class DesktopTabletPatientsTest : PatientScenarios(DesktopApp(TABLET))

class WebPatientsTest : PatientScenarios(WebApp())

class WebPhonePatientsTest : PatientScenarios(WebApp(PHONE))

class WebTabletPatientsTest : PatientScenarios(WebApp(TABLET))

/** EXIT-12 for the patient forms */
abstract class PatientWindowCloseScenarios(private val desktop: DesktopApp) : LiveScenarios(desktop) {

    @Test
    fun closingTheWindowOnAHalfFilledPatientFormAsksFirst() {
        val patient = ServerFixtures.patient()
        driver.loginAsAdmin()
        driver.clickTag("patient_register_button")
        driver.type("register_last_name_field", HALF_TYPED)
        assertAsksAndStays("register_last_name_field")
        driver.clickTag("register_cancel_button")
        driver.clickTag(LEAVE_BUTTON)

        driver.openRecord(patient)
        driver.clickTag("record_edit_button")
        driver.type("edit_last_name_field", HALF_TYPED)
        assertAsksAndStays("edit_last_name_field")
        desktop.closeWindow()
        driver.clickTag(LEAVE_BUTTON)
        assertCloses()
    }

    @Test
    fun closingTheWindowOnAnUntouchedRegistrationDoesNotAsk() {
        driver.loginAsAdmin()
        driver.clickTag("patient_register_button")
        driver.waitForTag("register_mrn_field")
        desktop.closeWindow()
        assertCloses()
    }

    @Test
    fun closingTheWindowOnAnUntouchedEditDoesNotAsk() {
        val patient = ServerFixtures.patient()
        driver.loginAsAdmin()
        driver.openRecord(patient)
        driver.clickTag("record_edit_button")
        driver.waitForTag("edit_last_name_field")
        desktop.closeWindow()
        assertCloses()
    }

    private fun assertAsksAndStays(field: String) {
        desktop.closeWindow()
        driver.clickTag(STAY_BUTTON)
        driver.waitUntil { !it.containsTag(STAY_BUTTON) }
        assertEquals(HALF_TYPED, driver.getHierarchy().find(field)?.text)
    }

    private fun assertCloses() {
        val deadline = System.nanoTime() + 10_000_000_000
        while (!desktop.hasExited && System.nanoTime() < deadline) Thread.sleep(200)
        assertTrue(desktop.hasExited, "the app must close")
    }
}

class DesktopPatientWindowCloseTest : PatientWindowCloseScenarios(DesktopApp())

class DesktopPhonePatientWindowCloseTest : PatientWindowCloseScenarios(DesktopApp(PHONE))

class DesktopTabletPatientWindowCloseTest : PatientWindowCloseScenarios(DesktopApp(TABLET))

/** EXIT-13 for the patient forms */
abstract class PatientTabCloseScenarios(private val web: WebApp) : LiveScenarios(web) {

    @Test
    fun leavingTheTabOnAHalfFilledPatientFormAsksFirst() {
        val patient = ServerFixtures.patient()
        driver.loginAsAdmin()
        driver.clickTag("patient_register_button")
        driver.waitForTag("register_last_name_field")
        assertFalse(web.asksBefore(WayOut.RELOAD), "nothing is typed yet")

        driver.waitForTag("patient_register_button", timeoutMs = 30_000)
        driver.clickTag("patient_register_button")
        driver.type("register_last_name_field", HALF_TYPED)
        assertAsksAndStays("register_last_name_field")
        driver.clickTag("register_cancel_button")
        driver.clickTag(LEAVE_BUTTON)

        driver.openRecord(patient)
        driver.clickTag("record_edit_button")
        driver.type("edit_last_name_field", HALF_TYPED)
        assertAsksAndStays("edit_last_name_field")
        driver.clickTag("edit_cancel_button")
        driver.clickTag(LEAVE_BUTTON)
        driver.waitForTag("record_edit_button")
        assertFalse(web.asksBefore(WayOut.RELOAD), "nothing is left to lose")
    }

    private fun assertAsksAndStays(field: String) = WayOut.entries.forEach { way ->
        assertTrue(web.asksBefore(way), "$way must ask")
        assertEquals(HALF_TYPED, driver.getHierarchy().find(field)?.text)
    }
}

class WebPatientTabCloseTest : PatientTabCloseScenarios(WebApp())

class WebPhonePatientTabCloseTest : PatientTabCloseScenarios(WebApp(PHONE))

class WebTabletPatientTabCloseTest : PatientTabCloseScenarios(WebApp(TABLET))
