package com.cramsan.hirsh.e2e

import com.cramsan.cmpbridge.find
import org.junit.Test
import kotlin.test.assertEquals

/** Section 5 of `docs/user-journeys.md`. */
abstract class FailureScenarios(app: AppUnderTest) : LiveScenarios(app) {

    /** FAIL-1 */
    @Test
    fun aPageThatCannotLoadIsLoadedOnceTheServerIsBack() {
        val stay = ServerFixtures.stay()
        driver.loginAsAdmin()
        driver.openRecord(stay.patient)
        ServerConnection.cut()
        driver.clickTag("record_edit_button")
        driver.waitForTag("load_error_retry_button")
        driver.waitUntil { it.containsText("No se pudo conectar con el servidor") }

        driver.clickTag("load_error_retry_button")
        driver.waitForTag("load_error_retry_button")

        ServerConnection.connect()
        driver.clickTag("load_error_retry_button")
        driver.waitForTag("edit_phone_field")
    }

    /** FAIL-2 */
    @Test
    fun aNoteThatCannotBeSavedIsKeptUntilItCan() {
        val stay = ServerFixtures.stay()
        driver.loginAsAdmin()
        driver.openOnlyStay(stay.patient)
        driver.clickTag("hosp_new_evolucion_button")
        driver.type("evo_new_subjective_field", "Escrita sin conexion")
        driver.type("evo_new_objective_field", "E2E signos vitales estables.")
        driver.type("evo_new_dx_descripcion_0", "Episodio depresivo")
        driver.selectOption("evo_new_pronostico_field", 0)
        driver.selectOption("evo_new_resultado_field", 0)
        ServerConnection.cut()
        driver.scrollUntilVisible("evo_new_save_button", "screen_scroll_container")
        driver.clickTag("evo_new_save_button")
        driver.waitUntil(timeoutMs = 20_000) { it.containsText("No se pudo guardar la evolucion") }
        assertEquals("Escrita sin conexion", driver.getHierarchy().find("evo_new_subjective_field")?.text)

        ServerConnection.connect()
        driver.clickTag("evo_new_save_button")
        driver.waitForTag("evo_view_print_button")
        driver.waitUntil { it.containsText("Escrita sin conexion") }
    }
}

class DesktopFailuresTest : FailureScenarios(DesktopApp())

class WebFailuresTest : FailureScenarios(WebApp())
