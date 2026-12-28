package com.cramsan.hirsh.e2e

import com.cramsan.cmpbridge.find
import com.cramsan.hirsh.e2e.ScreenSize.PHONE
import com.cramsan.hirsh.e2e.ScreenSize.TABLET
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Section 4.10 of `docs/user-journeys.md`. What the admission form offers of it is in [StayScenarios]. */
abstract class FacilityScenarios(app: AppUnderTest) : LiveScenarios(app) {

    /** SVC-2 */
    @Test
    fun aServiceCanBeAddedDeactivatedAndReactivated() {
        val code = newCode()
        openServices()
        driver.clickTag("services_add_button")
        driver.type("service_name_field", "Servicio $code")
        driver.type("service_code_field", code)
        driver.selectOption("service_type_field", "Emergencia")
        driver.clickTag("service_confirm_button")
        driver.waitUntil { !it.containsTag("service_confirm_button") && it.containsTag("service_row_$code") }

        reopenServices()
        assertTrue(row(code).containsText("Servicio $code"))
        assertTrue(row(code).containsText("Emergencia"))
        assertTrue(row(code).containsText("Activo"))
        driver.clickTag("service_deactivate_$code")
        driver.clickTag("service_deactivate_confirm_button")
        driver.waitUntil { it.containsTag("service_reactivate_$code") }

        reopenServices()
        assertTrue(row(code).containsText("Inactivo"))
        driver.clickTag("service_reactivate_$code")
        driver.waitUntil { it.containsTag("service_deactivate_$code") }

        reopenServices()
        assertTrue(row(code).containsText("Activo"))
    }

    /** SVC-3 */
    @Test
    fun aServiceCanBeEditedButNotItsCode() {
        val service = ServerFixtures.emptyService()
        val name = "Renombrado ${service.code}"
        openServices()
        driver.clickTag("service_edit_${service.code}")
        driver.type("service_name_field", name)
        driver.type("service_code_field", "OTRO")
        assertEquals(service.code, driver.getHierarchy().find("service_code_field")?.text)
        driver.type("service_location_field", "Pabellon 2")
        driver.type("service_capacity_field", "24")
        driver.clickTag("service_confirm_button")
        driver.waitUntil { !it.containsTag("service_confirm_button") }

        reopenServices()
        assertTrue(row(service.code).containsText(name))
        driver.clickTag("service_beds_${service.code}")
        driver.waitForTag("service_beds_add_button")
        driver.waitUntil { it.containsText("Pabellon 2") && it.containsText("Camas autorizadas: 24") }
    }

    /** SVC-4. What the message under the field says is checked by `ServicesViewModelTest`. */
    @Test
    fun aServiceCodeAlreadyInUseIsExplained() {
        val existing = ServerFixtures.emptyService()
        val code = newCode()
        openServices()
        driver.clickTag("services_add_button")
        driver.type("service_name_field", "Servicio $code")
        driver.type("service_code_field", existing.code)
        driver.selectOption("service_type_field", "Hospitalizacion")
        driver.clickTag("service_confirm_button")
        driver.waitUntil { it.containsText("Revisa el campo marcado") }
        assertTrue(driver.isMarkedInvalid("service_code_field", unmarkedTag = "service_name_field"))

        driver.type("service_code_field", code)
        driver.clickTag("service_confirm_button")
        driver.waitUntil { !it.containsTag("service_confirm_button") && it.containsTag("service_row_$code") }
    }

    /** BED-1 */
    @Test
    fun bedsCanBeAddedOneAtATimeAndAsARange() {
        val service = ServerFixtures.emptyService()
        openBeds(service)
        addBeds("A-12")
        driver.waitUntil { it.tagsWithPrefix("bed_row_") == listOf("bed_row_A-12") }
        addBeds("08-10")

        reopenBeds(service)
        driver.waitUntil { it.tagsWithPrefix("bed_row_").size == 4 }
        assertEquals(listOf("08", "09", "10", "A-12").map { "bed_row_$it" }, driver.getHierarchy().tagsWithPrefix("bed_row_"))
        assertTrue(driver.getHierarchy().containsText("Total 4 · Disponibles 4"))
    }

    /** BED-2. What the message under the field says is checked by `ServiceBedsViewModelTest`. */
    @Test
    fun bedNumbersThatCannotBeAddedAreExplained() {
        val service = ServerFixtures.emptyService()
        ServerFixtures.bed(service, "02")
        openBeds(service)
        driver.clickTag("service_beds_add_button")
        val unmarked = driver.waitForTag("beds_numbers_field").height
        listOf("05-01", "01-03").forEach { refused ->
            driver.type("beds_numbers_field", refused)
            driver.waitUntil { it.find("beds_numbers_field")?.height == unmarked }
            driver.clickTag("beds_confirm_button")
            driver.waitUntil { checkNotNull(it.find("beds_numbers_field")).height > unmarked }
        }

        driver.type("beds_numbers_field", "01, 03")
        driver.clickTag("beds_confirm_button")
        driver.waitUntil { !it.containsTag("beds_confirm_button") }
        reopenBeds(service)
        driver.waitUntil { page -> page.tagsWithPrefix("bed_row_") == listOf("01", "02", "03").map { "bed_row_$it" } }
    }

    /** BED-3 */
    @Test
    fun aBedCanBeReservedPutUnderMaintenanceAndMadeAvailable() {
        val service = ServerFixtures.emptyService()
        ServerFixtures.bed(service, "01")
        openBeds(service)
        listOf(
            "bed_reserved_01" to "Reservada",
            "bed_maintenance_01" to "Mantenimiento",
            "bed_available_01" to "Disponible",
        ).forEach { (action, state) ->
            driver.clickTag(action)
            driver.waitUntil { it.find("bed_row_01")?.containsText(state) == true }
            reopenBeds(service)
            driver.waitUntil { it.find("bed_row_01")?.containsText(state) == true }
        }
    }

    private fun newCode() = "E2E-${System.nanoTime().toString().takeLast(8)}"

    private fun row(code: String) = checkNotNull(driver.getHierarchy().find("service_row_$code"))

    private fun openServices() {
        driver.loginAsAdmin()
        reopenServices()
    }

    /** From another page, so that the list is what the server has. */
    private fun reopenServices() {
        driver.clickTag("nav_profile")
        driver.waitForTag("profile_current_password_field")
        driver.clickTag("nav_services")
        driver.waitForTag("services_add_button")
        driver.waitUntil(timeoutMs = 15_000) { it.tagsWithPrefix("service_row_").isNotEmpty() }
    }

    private fun openBeds(service: ServiceOnServer) {
        driver.loginAsAdmin()
        reopenBeds(service)
    }

    private fun reopenBeds(service: ServiceOnServer) {
        reopenServices()
        driver.clickTag("service_beds_${service.code}")
        driver.waitForTag("service_beds_add_button")
    }

    private fun addBeds(numbers: String) {
        driver.clickTag("service_beds_add_button")
        driver.type("beds_numbers_field", numbers)
        driver.clickTag("beds_confirm_button")
        driver.waitUntil { !it.containsTag("beds_confirm_button") }
    }
}

class DesktopFacilityTest : FacilityScenarios(DesktopApp())

class DesktopPhoneFacilityTest : FacilityScenarios(DesktopApp(PHONE))

class DesktopTabletFacilityTest : FacilityScenarios(DesktopApp(TABLET))

class WebFacilityTest : FacilityScenarios(WebApp())

class WebPhoneFacilityTest : FacilityScenarios(WebApp(PHONE))

class WebTabletFacilityTest : FacilityScenarios(WebApp(TABLET))
