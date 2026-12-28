package com.cramsan.hirsh.e2e

import com.cramsan.cmpbridge.driver.BridgeDriver
import com.cramsan.cmpbridge.find
import com.cramsan.hirsh.e2e.ScreenSize.PHONE
import com.cramsan.hirsh.e2e.ScreenSize.TABLET
import com.cramsan.hirsh.model.BedStatus
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private const val PAGE = "screen_scroll_container"
private const val NOT_ACTIVE = "Esta hospitalizacion ya no esta activa"

/**
 * Section 4.4 of `docs/user-journeys.md`, and what of 4.10 and 5 shows on the admission form. The
 * services are each scenario's own, as they are about which beds are free.
 */
abstract class StayScenarios(app: AppUnderTest) : LiveScenarios(app) {

    /** STAY-3 */
    @Test
    fun aServiceWithoutFreeBedsSaysSo() {
        val withoutBeds = ServerFixtures.emptyService()
        val full = ServerFixtures.emptyService()
        ServerFixtures.stay(ServerFixtures.bed(full))
        openAdmission(ServerFixtures.patient())
        driver.selectOption("admision_servicio_field", withoutBeds.name)
        driver.waitUntil { it.containsText("Este servicio no tiene camas registradas") }

        driver.selectOption("admision_servicio_field", full.name)
        driver.waitUntil { it.containsText("Todas las camas de este servicio estan ocupadas o fuera de uso") }
        assertFalse(driver.getHierarchy().containsText("Este servicio no tiene camas registradas"))
    }

    /** SVC-5 and BED-4 */
    @Test
    fun onlyActiveServicesAndFreeBedsAreOffered() {
        val service = ServerFixtures.emptyService()
        ServerFixtures.bed(service, "11")
        ServerFixtures.bed(service, "22", BedStatus.RESERVED)
        ServerFixtures.bed(service, "33", BedStatus.MAINTENANCE)
        ServerFixtures.stay(ServerFixtures.bed(service, "44"))
        val inactive = ServerFixtures.emptyService()
        ServerFixtures.deactivate(inactive)
        openAdmission(ServerFixtures.patient())

        driver.clickTag("admision_servicio_field")
        driver.waitUntil { it.tagOfNodeContaining(service.name, "admision_servicio_field_option_") != null }
        val offered = driver.getHierarchy()
        assertEquals(null, offered.tagOfNodeContaining(inactive.name, "admision_servicio_field_option_"))
        driver.clickTag(checkNotNull(offered.tagOfNodeContaining(service.name, "admision_servicio_field_option_")))

        driver.openBeds()
        assertEquals(listOf("11"), driver.offeredBeds())
    }

    /** STAY-2, STAY-9 and BED-5 */
    @Test
    fun aBedIsOccupiedUntilTheDischarge() {
        ensureAdmissionCatalog()
        val patient = ServerFixtures.patient()
        val bed = ServerFixtures.bed(ServerFixtures.emptyService())
        openAdmission(patient)
        driver.fillAdmission(bed)
        driver.clickTag("admision_submit_button")
        driver.waitForTag("hosp_open_hc_button")
        assertTrue(driver.getHierarchy().containsText(bed.number), "the stay must show its bed")

        openBedsOf(bed.service)
        val occupied = driver.getHierarchy()
        assertTrue(occupied.containsText("Ocupadas 1"), occupied.allTexts().toString())
        val row = checkNotNull(occupied.find("bed_row_${bed.number}"))
        assertTrue(row.containsText("Ocupada"))
        assertTrue(row.containsText(patient.fullName), "the bed must show who is in it")
        assertEquals(emptyList(), BedStatus.entries.flatMap { row.tagsWithPrefix("bed_${it.name.lowercase()}_") }, "it can't be changed")

        driver.openOnlyStay(patient)
        driver.discharge()
        openBedsOf(bed.service)
        driver.waitForTag("bed_reserved_${bed.number}")
        val free = checkNotNull(driver.getHierarchy().find("bed_row_${bed.number}"))
        assertTrue(free.containsText("Disponible"))
        assertFalse(free.containsText(patient.fullName))
    }

    /** STAY-7 and STAY-10 */
    @Test
    fun aDischargeSaysWhatIsMissingAndKeepsTheFollowUp() {
        val stay = ServerFixtures.stay()
        driver.loginAsAdmin()
        driver.openOnlyStay(stay.patient)
        driver.clickTag("hosp_discharge_button")
        driver.waitForTag("discharge_submit_button")
        driver.clickTag("discharge_submit_button")
        driver.waitUntil { it.containsText("Revisa los 3 campos marcados") }

        driver.selectOption("discharge_type_field", "Alta voluntaria")
        driver.selectOption("discharge_condition_field", "Recuperado")
        val first = chooseDiagnosis("F32")
        driver.clickTag("discharge_diagnosis_clear_button")
        val second = chooseDiagnosis("F41")
        driver.type("discharge_next_appointment_field", "15/03/2031")
        driver.type("discharge_follow_up_field", "Control ambulatorio en 15 dias")
        driver.clickTag("discharge_submit_button")
        driver.waitUntil { it.containsTag("hosp_open_hc_button") && !it.containsTag("discharge_submit_button") }

        // From the record again, so that it is what the server has.
        driver.openOnlyStay(stay.patient)
        driver.waitUntil { it.containsText("15/03/2031") }
        val texts = driver.getHierarchy().allTexts()
        listOf("Alta voluntaria", "Recuperado", second, "Control ambulatorio en 15 dias").forEach {
            assertTrue(it in texts, "$it is not in $texts")
        }
        assertFalse(first in texts, "the diagnosis that was changed must be gone")
    }

    /** STAY-11 */
    @Test
    fun aDischargedStayIsReadButTakesNoNewNote() {
        val physician = ServerFixtures.account(StaffRole.ATTENDING_PHYSICIAN, canSign = true)
        val stay = ServerFixtures.stay()
        val note = ServerFixtures.signedNote(stay, "Nota del ingreso.", physician)
        ServerFixtures.discharge(stay)
        driver.login(physician)
        driver.openOnlyStay(stay.patient)
        assertFalse(driver.getHierarchy().containsTag("hosp_new_evolucion_button"))
        assertFalse(driver.getHierarchy().containsTag("hosp_discharge_button"))
        driver.scrollUntilVisible("evo_card_$note", PAGE)
        driver.clickTag("evo_card_$note")
        driver.waitForTag("evo_view_print_button")
        driver.waitUntil { it.containsText("Nota del ingreso.") }
    }

    /** STAY-11: with the stay open since before the discharge, the button is still there to be clicked. */
    @Test
    fun aNoteCannotBeStartedOnceSomeoneElseDischarged() {
        val stay = ServerFixtures.stay()
        driver.loginAsAdmin()
        driver.openOnlyStay(stay.patient)
        driver.waitForTag("hosp_new_evolucion_button")
        ServerFixtures.discharge(stay)
        driver.clickTag("hosp_new_evolucion_button")
        driver.waitUntil { it.containsText(NOT_ACTIVE) }
        assertFalse(driver.getHierarchy().containsTag("evo_new_subjective_field"))
        assertFalse(driver.getHierarchy().containsTag("evo_new_save_button"))

        driver.clickTag("encounter_close_button")
        driver.waitForTag("hosp_open_hc_button")
        driver.waitUntil { !it.containsTag("hosp_new_evolucion_button") }
    }

    /** FAIL-5 */
    @Test
    fun aBedTakenMeanwhileIsExplainedAndAnotherCanBeChosen() {
        ensureAdmissionCatalog()
        val service = ServerFixtures.emptyService()
        val wanted = ServerFixtures.bed(service, "11")
        ServerFixtures.bed(service, "22")
        openAdmission(ServerFixtures.patient())
        driver.fillAdmission(wanted)
        ServerFixtures.stay(wanted)
        driver.clickTag("admision_submit_button")
        driver.waitUntil { it.containsText("La cama elegida ya no esta disponible") }
        assertEquals("Ingreso E2E", driver.getHierarchy().find("admision_motivo_field")?.text)

        driver.openBeds()
        assertEquals(listOf("22"), driver.offeredBeds())
        driver.clickTag("admision_cama_field_option_0")
        driver.clickTag("admision_submit_button")
        driver.waitForTag("hosp_open_hc_button")
        assertTrue("22" in driver.getHierarchy().allTexts(), "the stay must be in the second bed")
    }

    private fun openAdmission(patient: PatientOnServer) {
        driver.loginAsAdmin()
        driver.openRecord(patient)
        driver.clickTag("record_new_hospitalization_button")
        driver.waitForTag("admision_submit_button")
    }

    private fun openBedsOf(service: ServiceOnServer) {
        driver.clickTag("nav_services")
        driver.waitForTag("services_add_button")
        driver.clickTag("service_beds_${service.code}")
        driver.waitUntil { it.tagsWithPrefix("bed_row_").isNotEmpty() }
    }

    /** Chooses the first diagnosis found for [code], and returns its code. */
    private fun chooseDiagnosis(code: String): String {
        driver.type("discharge_diagnosis_field", code)
        driver.waitUntil { page -> page.find("discharge_diagnosis_option_0")?.containsText(code) == true }
        driver.clickTag("discharge_diagnosis_option_0")
        driver.waitForTag("discharge_diagnosis_selected")
        return checkNotNull(driver.getHierarchy().firstTextMatching { it.startsWith(code) && " · " in it }).substringBefore(" · ")
    }

    private fun BridgeDriver.offeredBeds(): List<String> {
        val page = getHierarchy()
        return page.tagsWithPrefix("admision_cama_field_option_").flatMap { checkNotNull(page.find(it)).allTexts() }
    }
}

/** Opens the list of beds, which can't be done until the beds of the chosen service arrive. */
fun BridgeDriver.openBeds() = waitUntil(timeoutMs = 15_000) {
    clickTag("admision_cama_field")
    runCatching { waitForTag("admision_cama_field_option_0", timeoutMs = 1_000) }.isSuccess
}

/** Fills in the admission form that is open, with [bed] and the first physician. */
fun BridgeDriver.fillAdmission(bed: BedOnServer) {
    selectOption("admision_servicio_field", bed.service.name)
    openBeds()
    clickTag(checkNotNull(getHierarchy().tagOfNodeContaining(bed.number, "admision_cama_field_option_")))
    selectOption("admision_medico_field", 0)
    type("admision_motivo_field", "Ingreso E2E")
}

class DesktopStaysTest : StayScenarios(DesktopApp())

class DesktopPhoneStaysTest : StayScenarios(DesktopApp(PHONE))

class DesktopTabletStaysTest : StayScenarios(DesktopApp(TABLET))

class WebStaysTest : StayScenarios(WebApp())

class WebPhoneStaysTest : StayScenarios(WebApp(PHONE))

class WebTabletStaysTest : StayScenarios(WebApp(TABLET))
