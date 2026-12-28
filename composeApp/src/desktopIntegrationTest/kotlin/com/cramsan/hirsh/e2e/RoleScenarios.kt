package com.cramsan.hirsh.e2e

import com.cramsan.cmpbridge.HierarchyNode
import com.cramsan.hirsh.e2e.StaffRole.ATTENDING_PHYSICIAN
import com.cramsan.hirsh.e2e.StaffRole.AUDITOR
import com.cramsan.hirsh.e2e.StaffRole.NURSING
import com.cramsan.hirsh.e2e.StaffRole.PSYCHOLOGIST
import com.cramsan.hirsh.e2e.StaffRole.RESIDENT
import com.cramsan.hirsh.e2e.StaffRole.SYSTEM_ADMIN
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The roles table of `docs/user-journeys.md`: what the backend allows, and so what the app may offer. */
private enum class Action(vararg val roles: StaffRole) {
    REGISTER_PATIENT(SYSTEM_ADMIN, ATTENDING_PHYSICIAN, RESIDENT),
    EDIT_PATIENT(SYSTEM_ADMIN, ATTENDING_PHYSICIAN, RESIDENT, NURSING),
    ADMIT(SYSTEM_ADMIN, ATTENDING_PHYSICIAN, RESIDENT),
    SEE_ACCESS_HISTORY(SYSTEM_ADMIN, AUDITOR),
    SEE_ALL_ACCESSES(SYSTEM_ADMIN, AUDITOR),
    DISCHARGE(SYSTEM_ADMIN, ATTENDING_PHYSICIAN),
    WRITE_NOTE(SYSTEM_ADMIN, ATTENDING_PHYSICIAN, RESIDENT, NURSING, PSYCHOLOGIST),
    SUSPEND_TREATMENT(SYSTEM_ADMIN, ATTENDING_PHYSICIAN),
    SEE_SCALES(SYSTEM_ADMIN, ATTENDING_PHYSICIAN, RESIDENT, NURSING, PSYCHOLOGIST),
    SIGN_NOTE(SYSTEM_ADMIN, ATTENDING_PHYSICIAN, NURSING, PSYCHOLOGIST),
    APPLY_SCALE(SYSTEM_ADMIN, ATTENDING_PHYSICIAN, RESIDENT, PSYCHOLOGIST),
    DOWNLOAD_PDF(SYSTEM_ADMIN, ATTENDING_PHYSICIAN, PSYCHOLOGIST),
    MANAGE_ACCOUNTS(SYSTEM_ADMIN),
    MANAGE_SERVICES(SYSTEM_ADMIN),
}

/** Section 2 of `docs/user-journeys.md`. */
abstract class RoleScenarios(app: AppUnderTest) : LiveScenarios(app) {

    /** ROLE-1 */
    @Test
    fun administratorIsOfferedWhatTheirRoleAllows() = assertOffered(SYSTEM_ADMIN)

    /** ROLE-2, ROLE-13 */
    @Test
    fun attendingPhysicianIsOfferedWhatTheirRoleAllows() = assertOffered(ATTENDING_PHYSICIAN)

    /** ROLE-2, ROLE-5, ROLE-13 */
    @Test
    fun residentIsOfferedWhatTheirRoleAllows() = assertOffered(RESIDENT)

    /** ROLE-2, ROLE-8, ROLE-13 */
    @Test
    fun nurseIsOfferedWhatTheirRoleAllows() = assertOffered(NURSING)

    /** ROLE-2, ROLE-10, ROLE-13 */
    @Test
    fun psychologistIsOfferedWhatTheirRoleAllows() = assertOffered(PSYCHOLOGIST)

    /** ROLE-11 */
    @Test
    fun auditorLandsOnTheAccessHistory() {
        val stay = ServerFixtures.stay()
        val author = ServerFixtures.account(ATTENDING_PHYSICIAN)
        ServerFixtures.unsignedNote(stay, "Nota de quien accede.", author)
        ServerFixtures.visits(stay.patient, 1)
        driver.login(ServerFixtures.account(AUDITOR))
        // Who did it and about whom, told apart but not named (D14).
        driver.waitUntil(timeoutMs = 15_000) { it.containsText(author.id.take(8)) && it.containsText(stay.patient.id.take(8)) }
        val names = with(stay.patient) { listOf(fullName, documentNumber, medicalRecordNumber) } +
            listOf(author.username, author.username.removePrefix("e2e"))
        names.forEach { assertFalse(driver.getHierarchy().containsText(it), "an auditor must not see $it") }
        driver.openMenu()
        val page = driver.getHierarchy()
        assertFalse(page.containsTag("load_error"), "an auditor must not land on a page the server refuses")
        assertFalse(page.containsTag("nav_patients"), "an auditor can't read patients")
    }

    /** AUDIT-1 */
    @Test
    fun auditorPagesThroughTheAccesses() {
        ServerFixtures.visits(ServerFixtures.patient(), 55)
        driver.login(ServerFixtures.account(AUDITOR))
        driver.waitUntil(timeoutMs = 15_000) { it.containsText("Accesos 1 a 50 de") }
        val newest = driver.getHierarchy().tagsWithPrefix("history_row_").toSet()

        driver.scrollUntilVisible("access_history_next_button", "screen_scroll_container")
        driver.clickTag("access_history_next_button")
        driver.waitUntil(timeoutMs = 15_000) { it.containsText("Accesos 51 a") }
        val older = driver.getHierarchy().tagsWithPrefix("history_row_").toSet()
        assertTrue(older.isNotEmpty())
        // Nothing the auditor does here is logged, so no access moves on to the next page meanwhile.
        assertEquals(emptySet(), newest intersect older)

        driver.clickTag("access_history_previous_button")
        driver.waitUntil(timeoutMs = 15_000) { it.containsText("Accesos 1 a 50 de") }
        assertEquals(newest, driver.getHierarchy().tagsWithPrefix("history_row_").toSet())
    }

    /** AUDIT-2 */
    @Test
    fun auditorFiltersTheAccesses() {
        val patient = ServerFixtures.patient()
        ServerFixtures.visits(patient, 2)
        val other = ServerFixtures.patient()
        ServerFixtures.visits(other, 1)
        driver.login(ServerFixtures.account(AUDITOR))
        fun rows() = driver.getHierarchy().tagsWithPrefix("history_row_")
        fun shortened(id: String) = id.take(8)

        // By patient: a click on one, wherever it shows.
        driver.waitUntil(timeoutMs = 15_000) { it.containsText(shortened(patient.id)) && it.containsText(shortened(other.id)) }
        driver.clickTag(checkNotNull(driver.getHierarchy().tagOfNodeContaining(shortened(patient.id), "history_patient_")))
        driver.waitUntil(timeoutMs = 15_000) { it.containsText("Accesos 1 a 2 de 2") }
        assertFalse(driver.getHierarchy().containsText(shortened(other.id)))

        // By day as well.
        driver.type("access_history_from_field", "01/01/2099")
        driver.waitForTag("history_empty")
        driver.type("access_history_from_field", "")
        driver.waitUntil(timeoutMs = 15_000) { rows().size == 2 }

        // By action instead of by patient.
        driver.clickTag("access_history_clear_patient")
        driver.waitUntil(timeoutMs = 15_000) { it.containsText(shortened(other.id)) }
        driver.clickTag("access_history_action_field")
        val login = "Inicio de sesion"
        driver.waitUntil { it.tagOfNodeContaining(login, "access_history_action_field_option_") != null }
        driver.clickTag(checkNotNull(driver.getHierarchy().tagOfNodeContaining(login, "access_history_action_field_option_")))
        driver.waitUntil(timeoutMs = 15_000) { page -> rows().isNotEmpty() && !page.containsText(shortened(patient.id)) }
    }

    /** ROLE-3 */
    @Test
    fun attendingPhysicianTakesAPatientFromAdmissionToDischarge() {
        val patient = ServerFixtures.patient()
        driver.login(ServerFixtures.account(ATTENDING_PHYSICIAN, canSign = true))
        driver.openRecord(patient)
        driver.admitPatient()
        driver.writeAndSignHistoriaClinica()
        driver.writeNote("Nota del medico tratante.")
        assertTrue(driver.getHierarchy().containsText("Registrada · solo lectura"))
        driver.clickTag("encounter_close_button")
        driver.waitForTag("hosp_discharge_button")
        driver.discharge()
    }

    /** ROLE-4, ROLE-6, NOTE-10 */
    @Test
    fun residentLeavesANoteThatAnAttendingPhysicianSigns() {
        val patient = ServerFixtures.patient()
        driver.login(ServerFixtures.account(RESIDENT))
        driver.openRecord(patient)
        driver.admitPatient()
        driver.writeNote("Nota del residente.")
        assertTrue(driver.getHierarchy().containsText("Pendiente de firma"))
        assertFalse(driver.getHierarchy().containsTag("evo_view_sign_button"), "a resident can't sign")

        app.stop()
        app.start()
        driver.login(ServerFixtures.account(ATTENDING_PHYSICIAN, canSign = true))
        driver.openOnlyStay(patient)
        openNote(driver.getHierarchy().tagsWithPrefix("evo_card_").single())
        driver.clickTag("evo_view_sign_button")
        driver.waitUntil { it.containsText("Registrada · solo lectura") }
        assertTrue(driver.getHierarchy().containsText("Nota del residente."))
    }

    /** ROLE-7 */
    @Test
    fun nurseEditsAPatientAndWritesANote() {
        val stay = ServerFixtures.stay()
        driver.login(ServerFixtures.account(NURSING, canSign = true))
        driver.openRecord(stay.patient)
        driver.clickTag("record_edit_button")
        driver.waitForTag("edit_phone_field")
        driver.type("edit_phone_field", "555-9999")
        driver.clickTag("edit_save_button")
        driver.waitUntil { it.containsTag("record_edit_button") && !it.containsTag("edit_phone_field") }
        assertTrue(driver.getHierarchy().containsText("555-9999"))

        driver.openOnlyStay(stay.patient)
        driver.writeNote("Nota de enfermeria.")
        assertTrue(driver.getHierarchy().containsText("Registrada · solo lectura"))
    }

    /** ROLE-9 */
    @Test
    fun psychologistAppliesAScaleAndDownloadsTheSignedNote() {
        val stay = ServerFixtures.stay()
        driver.login(ServerFixtures.account(PSYCHOLOGIST, canSign = true))
        driver.openOnlyStay(stay.patient)
        driver.writeNote("Nota de psicologia.")
        driver.clickTag("evo_view_apply_scale_button")
        driver.waitForTag("scale_item_q1", timeoutMs = 15_000)
        answerPhq9(suicidalThoughts = false)
        driver.scrollUntilVisible("scale_save_button", "screen_scroll_container")
        driver.clickTag("scale_save_button")
        driver.waitForTag("pdf_download_button")
        driver.clickTag("pdf_download_button")
        val location = savedPdfLocation()
        assertTrue(location.substringAfterLast('/').startsWith("evolucion-${stay.patient.medicalRecordNumber}"), location)
    }

    /** ROLE-12 */
    @Test
    fun signerWithoutALicenseIsToldWhyTheirNoteIsNotSigned() {
        val stay = ServerFixtures.stay()
        driver.login(ServerFixtures.account(ATTENDING_PHYSICIAN, canSign = false))
        driver.openOnlyStay(stay.patient)
        driver.writeNote("Nota sin colegiatura.")
        assertTrue(driver.getHierarchy().containsText("Pendiente de firma"))
        driver.waitUntil { it.containsText("CMP") }
    }

    /** Walks from the patient list down to a note, as [role], and compares what is offered with the table. */
    private fun assertOffered(role: StaffRole) {
        val physician = ServerFixtures.account(ATTENDING_PHYSICIAN, canSign = true)
        val notAdmitted = ServerFixtures.patient()
        val stay = ServerFixtures.stay()
        val signed = ServerFixtures.signedNote(stay, "Nota firmada.", physician, drug = "Sertralina")
        val unsigned = ServerFixtures.unsignedNote(stay, "Nota sin firmar.", physician)

        driver.login(ServerFixtures.account(role, canSign = true))
        val offered = mutableSetOf<Action>()
        driver.waitForTag("patient_search_field")
        driver.openMenu()
        offered += driver.getHierarchy().offered(
            "patient_register_button" to Action.REGISTER_PATIENT,
            "nav_access_history" to Action.SEE_ALL_ACCESSES,
            "nav_accounts" to Action.MANAGE_ACCOUNTS,
            "nav_services" to Action.MANAGE_SERVICES,
        )

        driver.openRecord(notAdmitted)
        offered += driver.getHierarchy().offered(
            "record_edit_button" to Action.EDIT_PATIENT,
            "record_new_hospitalization_button" to Action.ADMIT,
            "record_history_link" to Action.SEE_ACCESS_HISTORY,
        )

        driver.openOnlyStay(stay.patient)
        driver.waitUntil(timeoutMs = 15_000) { it.containsText("Cada 24 h") && !it.containsText("Cargando") }
        offered += driver.getHierarchy().offered(
            "hosp_discharge_button" to Action.DISCHARGE,
            "hosp_new_evolucion_button" to Action.WRITE_NOTE,
            "treatment_suspend_" to Action.SUSPEND_TREATMENT,
            "hosp_scales_section" to Action.SEE_SCALES,
        )

        openNote("evo_card_$signed")
        offered += driver.getHierarchy().offered(
            "evo_view_apply_scale_button" to Action.APPLY_SCALE,
            "pdf_download_button" to Action.DOWNLOAD_PDF,
        )
        driver.clickTag("encounter_close_button")
        driver.waitForTag("hosp_open_hc_button")

        openNote("evo_card_$unsigned")
        offered += driver.getHierarchy().offered("evo_view_sign_button" to Action.SIGN_NOTE)

        val allowed = Action.entries.filter { role in it.roles }.toSet()
        assertEquals(emptySet(), offered - allowed, "$role is offered what the server refuses")
        assertEquals(emptySet(), allowed - offered, "$role is not offered what the server allows")
    }

    private fun HierarchyNode.offered(vararg actions: Pair<String, Action>): Set<Action> =
        actions.filter { (tag, _) -> tagsWithPrefix(tag).isNotEmpty() }.map { it.second }.toSet()

    private fun openNote(card: String) {
        driver.scrollUntilVisible(card, "screen_scroll_container")
        driver.clickTag(card)
        driver.waitForTag("evo_view_print_button")
    }
}

class DesktopRolesTest : RoleScenarios(DesktopApp())

class WebRolesTest : RoleScenarios(WebApp())
