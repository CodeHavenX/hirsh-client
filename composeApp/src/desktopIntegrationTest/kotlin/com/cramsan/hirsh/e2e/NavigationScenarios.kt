package com.cramsan.hirsh.e2e

import com.cramsan.cmpbridge.HierarchyNode
import com.cramsan.cmpbridge.find
import com.cramsan.hirsh.e2e.StaffRole.ATTENDING_PHYSICIAN
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private const val PAGE = "screen_scroll_container"

/** What a warning about losing typed data must offer: the tags are for the app to adopt (EXIT-11). */
private const val STAY_BUTTON = "leave_cancel_button"
private const val LEAVE_BUTTON = "leave_confirm_button"

/** Section 3 of `docs/user-journeys.md`. */
abstract class NavigationScenarios(app: AppUnderTest) : LiveScenarios(app) {

    /** NAV-1. Which entry is marked can't be read from outside the app; the screenshots of `AppScaffoldPreview` show it. */
    @Test
    fun everyMenuEntryOpensItsPage() {
        driver.loginAsAdmin()
        val pages = mapOf(
            "nav_access_history" to "access_history_title",
            "nav_profile" to "profile_current_password_field",
            "nav_accounts" to "accounts_add_button",
            "nav_services" to "services_add_button",
            "nav_patients" to "patient_search_field",
        )
        pages.forEach { (entry, onPage) ->
            driver.clickTag(entry)
            driver.waitUntil { page -> pages.values.filter { page.containsTag(it) } == listOf(onPage) }
        }
    }

    /** NAV-3 */
    @Test
    fun aNoteIsFoundThroughItsPatientAndStay() {
        val stay = ServerFixtures.stay()
        val note = ServerFixtures.unsignedNote(stay, "Nota que buscar.")
        driver.loginAsAdmin()
        driver.openOnlyStay(stay.patient)
        driver.scrollUntilVisible("evo_card_$note", PAGE)
        driver.clickTag("evo_card_$note")
        driver.waitForTag("evo_view_print_button")
        driver.waitUntil { it.containsText("Nota que buscar.") }
    }

    /** NAV-4 */
    @Test
    fun anAppliedScaleOpensTheNoteItWasAppliedOn() {
        val stay = ServerFixtures.stay()
        val note = ServerFixtures.unsignedNote(stay, "Nota con escala.")
        ServerFixtures.unsignedNote(stay, "Otra nota.")
        val scale = ServerFixtures.appliedScale(stay, note)
        driver.loginAsAdmin()
        driver.openOnlyStay(stay.patient)
        driver.scrollUntilVisible("hosp_scale_$scale", PAGE)
        driver.clickTag("hosp_scale_$scale")
        driver.waitForTag("evo_view_print_button")
        driver.waitUntil { it.containsText("Nota con escala.") }
    }

    /** NAV-5 */
    @Test
    fun aServicesBedsLeadBackToTheServices() {
        val service = ServerFixtures.emptyService()
        driver.loginAsAdmin()
        driver.clickTag("nav_services")
        driver.waitForTag("services_add_button")
        driver.scrollUntilVisible("service_beds_${service.code}", PAGE)
        driver.clickTag("service_beds_${service.code}")
        driver.waitForTag("service_beds_add_button")
        assertTrue(driver.getHierarchy().containsText(service.name))
        driver.clickTag("service_beds_back_button")
        driver.waitForTag("services_add_button")
    }

    /** NAV-6 and NAV-7, for beds. `AdmissionTripTest` covers services and physicians, which take an empty server. */
    @Test
    fun bedsCanBeAddedInTheMiddleOfAnAdmission() {
        val patient = ServerFixtures.patient()
        val service = ServerFixtures.emptyService()
        driver.loginAsAdmin()
        driver.openRecord(patient)
        driver.clickTag("record_new_hospitalization_button")
        driver.type("admision_motivo_field", "Motivo a medio escribir")
        driver.clickTag("admision_servicio_field")
        driver.waitUntil { it.tagOfNodeContaining(service.name, "admision_servicio_field_option_") != null }
        driver.clickTag(checkNotNull(driver.getHierarchy().tagOfNodeContaining(service.name, "admision_servicio_field_option_")))
        driver.clickTag("admision_no_beds_link")
        driver.waitForTag("service_beds_add_button")
        assertTrue(driver.getHierarchy().containsText(service.name))

        driver.clickTag("service_beds_back_button")
        driver.waitForTag("admision_submit_button")
        assertEquals("Motivo a medio escribir", driver.getHierarchy().valueOf("admision_motivo_field"))
        assertTrue(driver.getHierarchy().containsText(service.name), "the service chosen must be kept")
    }

    /** EXIT-1 */
    @Test
    fun cancellingARegistrationSavesNothing() {
        val name = "Cancelado${System.nanoTime().toString().takeLast(8)}"
        val other = ServerFixtures.patient()
        driver.loginAsAdmin()
        driver.clickTag("patient_register_button")
        driver.type("register_first_name_field", name)
        driver.scrollUntilVisible("register_cancel_button", PAGE)
        driver.clickTag("register_cancel_button")
        driver.clickTag(LEAVE_BUTTON)
        driver.type("patient_search_field", other.medicalRecordNumber)
        driver.waitUntil { it.tagsWithPrefix("patient_row_").size == 1 }
        driver.type("patient_search_field", name)
        driver.waitUntil { it.tagsWithPrefix("patient_row_").isEmpty() }
    }

    /** EXIT-2 */
    @Test
    fun cancellingAnEditLeavesThePatientAsTheyWere() {
        val patient = ServerFixtures.patient()
        driver.loginAsAdmin()
        driver.openRecord(patient)
        driver.clickTag("record_edit_button")
        driver.type("edit_phone_field", "555-9999")
        driver.scrollUntilVisible("edit_cancel_button", PAGE)
        driver.clickTag("edit_cancel_button")
        driver.clickTag(LEAVE_BUTTON)
        driver.waitUntil { it.containsTag("record_edit_button") && !it.containsTag("edit_phone_field") }
        assertTrue(driver.getHierarchy().containsText("555-0100"))
        assertFalse(driver.getHierarchy().containsText("555-9999"))
    }

    /** EXIT-3: nothing is typed, as what was would have to be asked about (EXIT-11). */
    @Test
    fun cancellingAnAdmissionCreatesNoStay() {
        val patient = ServerFixtures.patient()
        driver.loginAsAdmin()
        driver.openRecord(patient)
        driver.clickTag("record_new_hospitalization_button")
        driver.clickTag("admision_cancel_button")
        driver.waitUntil { it.containsTag("record_edit_button") && !it.containsTag("admision_cancel_button") }
        assertEquals(emptyList(), driver.getHierarchy().tagsWithPrefix("hosp_card_"))
    }

    /** EXIT-4 */
    @Test
    fun cancellingADischargeKeepsTheStayActive() {
        val stay = ServerFixtures.stay()
        driver.loginAsAdmin()
        driver.openOnlyStay(stay.patient)
        driver.clickTag("hosp_discharge_button")
        driver.waitForTag("discharge_type_field")
        driver.scrollUntilVisible("discharge_cancel_button", PAGE)
        driver.clickTag("discharge_cancel_button")
        driver.waitUntil { it.containsTag("hosp_discharge_button") && !it.containsTag("discharge_type_field") }
    }

    /** EXIT-6 */
    @Test
    fun closingAnEmptyNoteLeadsBackToTheStay() {
        openNewNote()
        driver.clickTag("encounter_close_button")
        driver.waitForTag("hosp_new_evolucion_button")
        assertEquals(emptyList(), driver.getHierarchy().tagsWithPrefix("evo_card_"))
    }

    /** EXIT-7 */
    @Test
    fun discardingANoteAsksFirst() {
        openNewNote()
        driver.type("evo_new_subjective_field", "Nota a medio escribir")
        driver.clickTag("evo_new_discard_button")
        driver.clickTag("evo_new_discard_cancel_button")
        driver.waitUntil { !it.containsTag("evo_new_discard_cancel_button") }
        assertEquals("Nota a medio escribir", driver.getHierarchy().valueOf("evo_new_subjective_field"))

        driver.clickTag("evo_new_discard_button")
        driver.clickTag("evo_new_discard_confirm_button")
        driver.waitForTag("hosp_new_evolucion_button")
        assertEquals(emptyList(), driver.getHierarchy().tagsWithPrefix("evo_card_"))
    }

    /** EXIT-8 */
    @Test
    fun closingAScaleSavesNothing() {
        openNewScale()
        driver.clickTag("scale_option_q1_1")
        driver.clickTag("encounter_close_button")
        driver.clickTag(LEAVE_BUTTON)
        driver.waitForTag("evo_view_print_button")
        driver.clickTag("encounter_close_button")
        driver.waitForTag("hosp_new_evolucion_button")
        driver.scrollUntilVisible("hosp_scales_section", PAGE)
        driver.waitUntil { it.containsText("Sin escalas aplicadas") }
    }

    /** EXIT-9, for accounts */
    @Test
    fun cancellingAnAccountDialogChangesNothing() {
        val account = ServerFixtures.account(ATTENDING_PHYSICIAN)
        val name = account.username
        driver.loginAsAdmin()
        driver.clickTag("nav_accounts")
        assertCancels("accounts_add_button", "account_add_cancel_button")
        driver.scrollUntilVisible("account_edit_$name", PAGE)
        assertCancels("account_edit_$name", "account_edit_cancel_button")
        assertCancels("account_reset_$name", "account_reset_cancel_button")
        assertCancels("account_deactivate_$name", "account_deactivate_cancel_button")
        assertTrue(driver.getHierarchy().containsTag("account_deactivate_$name"), "the account must still be active")
        assertTrue(ServerFixtures.canSignIn(name, account.password), "the password must still work")
    }

    /** EXIT-9, for services and beds */
    @Test
    fun cancellingAServiceOrBedDialogChangesNothing() {
        val service = ServerFixtures.emptyService()
        driver.loginAsAdmin()
        driver.clickTag("nav_services")
        assertCancels("services_add_button", "service_cancel_button")
        driver.scrollUntilVisible("service_deactivate_${service.code}", PAGE)
        assertCancels("service_edit_${service.code}", "service_cancel_button")
        assertCancels("service_deactivate_${service.code}", "service_deactivate_cancel_button")
        assertTrue(driver.getHierarchy().containsTag("service_deactivate_${service.code}"), "the service must still be active")

        driver.clickTag("service_beds_${service.code}")
        driver.clickTag("service_beds_add_button")
        driver.type("beds_numbers_field", "01")
        driver.clickTag("beds_cancel_button")
        driver.waitUntil { !it.containsTag("beds_cancel_button") }
        assertEquals(emptyList(), driver.getHierarchy().tagsWithPrefix("bed_row_"))
    }

    /** EXIT-9, for treatments */
    @Test
    fun cancellingASuspensionKeepsTheTreatment() {
        val stay = ServerFixtures.stay()
        val physician = ServerFixtures.account(ATTENDING_PHYSICIAN, canSign = true)
        ServerFixtures.signedNote(stay, "Nota con receta.", physician, drug = "Sertralina")
        driver.login(physician)
        driver.openOnlyStay(stay.patient)
        driver.waitUntil(timeoutMs = 15_000) { it.tagsWithPrefix("treatment_suspend_").size == 1 }
        val suspend = driver.getHierarchy().tagsWithPrefix("treatment_suspend_").single()
        driver.scrollUntilVisible(suspend, PAGE)
        driver.clickTag(suspend)
        driver.type("treatment_suspend_reason_field", "Motivo a medio escribir")
        driver.clickTag("treatment_suspend_dismiss_button")
        driver.waitUntil { !it.containsTag("treatment_suspend_dismiss_button") }
        assertTrue(driver.getHierarchy().containsTag(suspend), "the treatment must still be active")
    }

    /** EXIT-11, for a new note */
    @Test
    fun closingAHalfWrittenNoteAsksFirst() {
        openNewNote()
        driver.type("evo_new_subjective_field", "A medio escribir")
        assertAsksBeforeLosing("evo_new_subjective_field", leaveWith = "encounter_close_button", endsOn = "hosp_new_evolucion_button")
    }

    /** EXIT-11, for the Historia Clinica */
    @Test
    fun closingAHalfWrittenHistoriaClinicaAsksFirst() {
        openStay()
        driver.clickTag("hosp_open_hc_button")
        driver.type("hc_field_edad", "A medio escribir")
        assertAsksBeforeLosing("hc_field_edad", leaveWith = "encounter_close_button", endsOn = "hosp_open_hc_button")
    }

    /** EXIT-11, for another section of the Historia Clinica, which would drop what isn't saved in this one. */
    @Test
    fun openingAnotherSectionAsksFirst() {
        openStay()
        driver.clickTag("hosp_open_hc_button")
        driver.type("hc_field_edad", "A medio escribir")
        assertAsksBeforeLosing("hc_field_edad", leaveWith = "hc_nav_MOTIVO_INGRESO", endsOn = "hc_motivo_option_riesgoSuicida")
    }

    /** EXIT-11, for a scale, which has nothing to lose until something is answered. */
    @Test
    fun closingAHalfAnsweredScaleAsksFirst() {
        openNewScale()
        driver.clickTag("encounter_close_button")
        driver.clickTag("evo_view_apply_scale_button")
        driver.clickTag("scale_option_q1_1")
        driver.waitUntil { it.containsText("1/9 items") }

        driver.clickTag("encounter_close_button")
        driver.clickTag(STAY_BUTTON)
        driver.waitUntil { !it.containsTag(STAY_BUTTON) }
        assertTrue(driver.getHierarchy().containsText("1/9 items"), "the answer must be kept")

        driver.clickTag("encounter_close_button")
        driver.clickTag(LEAVE_BUTTON)
        driver.waitForTag("evo_view_apply_scale_button")
    }

    /** EXIT-11, for an admission */
    @Test
    fun leavingAHalfFilledAdmissionAsksFirst() {
        val patient = ServerFixtures.patient()
        driver.loginAsAdmin()
        driver.openRecord(patient)
        driver.clickTag("record_new_hospitalization_button")
        driver.type("admision_motivo_field", "A medio escribir")
        assertAsksBeforeLosing("admision_motivo_field", leaveWith = "nav_patients", endsOn = "patient_search_field")
    }

    /** EXIT-11, for a discharge */
    @Test
    fun leavingAHalfFilledDischargeAsksFirst() {
        openStay()
        driver.clickTag("hosp_discharge_button")
        driver.scrollUntilVisible("discharge_follow_up_field", PAGE)
        driver.type("discharge_follow_up_field", "A medio escribir")
        assertAsksBeforeLosing("discharge_follow_up_field", leaveWith = "nav_patients", endsOn = "patient_search_field")
    }

    private fun assertAsksBeforeLosing(field: String, leaveWith: String, endsOn: String) {
        driver.clickTag(leaveWith)
        driver.waitForTag(STAY_BUTTON, timeoutMs = 3_000)
        driver.clickTag(STAY_BUTTON)
        driver.waitUntil { !it.containsTag(STAY_BUTTON) }
        assertEquals("A medio escribir", driver.getHierarchy().valueOf(field))
        driver.clickTag(leaveWith)
        driver.clickTag(LEAVE_BUTTON)
        driver.waitForTag(endsOn)
    }

    private fun assertCancels(openWith: String, cancelWith: String) {
        driver.clickTag(openWith)
        driver.clickTag(cancelWith)
        driver.waitUntil { !it.containsTag(cancelWith) }
    }

    private fun openStay() {
        val stay = ServerFixtures.stay()
        driver.loginAsAdmin()
        driver.openOnlyStay(stay.patient)
    }

    private fun openNewNote() {
        openStay()
        driver.clickTag("hosp_new_evolucion_button")
        driver.waitForTag("evo_new_subjective_field")
    }

    private fun openNewScale() {
        val stay = ServerFixtures.stay()
        val note = ServerFixtures.unsignedNote(stay, "Nota sin escala.")
        driver.loginAsAdmin()
        driver.openNewScale(stay, note)
    }

    private fun HierarchyNode.valueOf(field: String): String? = find(field)?.text
}

class DesktopNavigationTest : NavigationScenarios(DesktopApp())

class WebNavigationTest : NavigationScenarios(WebApp())

/** NAV-8: at sizes where the menu isn't always open. */
abstract class CollapsedMenuScenarios(app: AppUnderTest) : LiveScenarios(app) {

    @Test
    fun theMenuOpensAndClosesOverThePage() {
        driver.loginAsAdmin()
        driver.waitForTag("nav_toggle_button")
        assertFalse(driver.getHierarchy().containsTag("nav_profile"), "the menu must start closed")

        driver.clickTag("nav_toggle_button")
        driver.clickTag("nav_profile")
        driver.waitForTag("profile_current_password_field")
        driver.waitUntil { !it.containsTag("nav_profile") }

        driver.openMenu()
        val page = driver.getHierarchy()
        val menuEnd = checkNotNull(page.find("nav_profile")).let { it.x + it.width }
        // The driver clicks the middle of what is beside the menu, which on a phone is under the menu.
        if (checkNotNull(page.find("nav_scrim")).let { it.x + it.width / 2 } < menuEnd) return
        driver.clickTag("nav_scrim")
        driver.waitUntil { !it.containsTag("nav_profile") }
        assertTrue(driver.getHierarchy().containsTag("profile_current_password_field"), "closing the menu must not change the page")
    }
}
