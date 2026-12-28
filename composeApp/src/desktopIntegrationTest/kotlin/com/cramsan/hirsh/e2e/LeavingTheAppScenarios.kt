package com.cramsan.hirsh.e2e

import com.cramsan.cmpbridge.find
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private const val FIELD = "evo_new_subjective_field"
private const val TYPED = "A medio escribir"

/** Leaving the app itself, which each platform does in a way of its own. */
abstract class LeavingTheAppScenarios(app: AppUnderTest) : LiveScenarios(app) {

    protected fun openNewNote() {
        val stay = ServerFixtures.stay()
        driver.loginAsAdmin()
        driver.openOnlyStay(stay.patient)
        driver.clickTag("hosp_new_evolucion_button")
        driver.waitForTag(FIELD)
    }

    protected fun openNewScale() {
        val stay = ServerFixtures.stay()
        val note = ServerFixtures.unsignedNote(stay, "Nota sin escala.")
        driver.loginAsAdmin()
        driver.openNewScale(stay, note)
    }

    protected fun assertNothingLost() = assertEquals(TYPED, driver.getHierarchy().find(FIELD)?.text)

    protected fun typeInNote() = driver.type(FIELD, TYPED)
}

/** EXIT-12 */
abstract class WindowCloseScenarios(private val desktop: DesktopApp) : LeavingTheAppScenarios(desktop) {

    @Test
    fun closingTheWindowOnAHalfFilledFormAsksFirst() {
        openNewNote()
        typeInNote()
        desktop.closeWindow()
        driver.clickTag("leave_cancel_button")
        driver.waitUntil { !it.containsTag("leave_cancel_button") }
        assertNothingLost()

        desktop.closeWindow()
        driver.clickTag("leave_confirm_button")
        desktop.assertCloses()
    }

    @Test
    fun closingTheWindowOnAnUntouchedFormDoesNotAsk() {
        openNewNote()
        desktop.closeWindow()
        desktop.assertCloses()
    }

    @Test
    fun closingTheWindowOnceTheFormIsSavedDoesNotAsk() {
        openNewNote()
        driver.clickTag("encounter_close_button")
        driver.waitForTag("hosp_new_evolucion_button")
        driver.writeNote("Nota guardada.")
        desktop.closeWindow()
        desktop.assertCloses()
    }

    @Test
    fun closingTheWindowOnAScaleAsksOnceSomethingIsAnswered() {
        openNewScale()
        driver.clickTag("scale_option_q1_1")
        desktop.closeWindow()
        driver.clickTag("leave_cancel_button")
        driver.waitUntil { !it.containsTag("leave_cancel_button") }
        assertTrue(driver.getHierarchy().containsText("1/9 items"), "the answer must be kept")

        driver.clickTag("encounter_close_button")
        driver.clickTag("leave_confirm_button")
        driver.clickTag("evo_view_apply_scale_button")
        driver.waitForTag("scale_item_q1")
        desktop.closeWindow()
        desktop.assertCloses()
    }

    private fun DesktopApp.assertCloses() {
        val deadline = System.nanoTime() + 10_000_000_000
        while (!hasExited && System.nanoTime() < deadline) Thread.sleep(200)
        assertTrue(hasExited, "the app must close")
    }
}

/** EXIT-13 */
abstract class TabCloseScenarios(private val web: WebApp) : LeavingTheAppScenarios(web) {

    @Test
    fun leavingTheTabOnAHalfFilledFormAsksFirst() {
        openNewNote()
        typeInNote()
        WayOut.entries.forEach { way ->
            assertTrue(web.asksBefore(way), "$way must ask")
            assertNothingLost()
        }
        assertTrue(web.asksBefore(WayOut.RELOAD, thenLeave = true))
        driver.waitForTag("patient_search_field", timeoutMs = 30_000)
    }

    @Test
    fun leavingTheTabOnAnUntouchedFormDoesNotAsk() {
        openNewNote()
        assertFalse(web.asksBefore(WayOut.RELOAD))
    }

    /** Also once what was typed is dropped, which must not go on asking on every other page. */
    @Test
    fun leavingTheTabOnceTheFormIsSavedOrDroppedDoesNotAsk() {
        val another = ServerFixtures.stay()
        openNewNote()
        typeInNote()
        driver.clickTag("encounter_close_button")
        driver.clickTag("leave_confirm_button")
        driver.waitForTag("hosp_new_evolucion_button")
        assertFalse(web.asksBefore(WayOut.RELOAD), "nothing is left to lose")

        driver.waitForTag("patient_search_field", timeoutMs = 30_000)
        driver.openOnlyStay(another.patient)
        driver.writeNote("Nota guardada.")
        assertFalse(web.asksBefore(WayOut.RELOAD), "the note is saved")
    }

    @Test
    fun leavingTheTabOnAScaleAsksWhileSomethingIsAnsweredAndNotSaved() {
        openNewScale()
        driver.clickTag("scale_option_q1_1")
        assertTrue(web.asksBefore(WayOut.RELOAD), "there is an answer to lose")
        assertTrue(driver.getHierarchy().containsText("1/9 items"), "the answer must be kept")

        answerPhq9(suicidalThoughts = false)
        driver.clickTag("scale_save_button")
        driver.waitForTag("evo_view_apply_scale_button")
        driver.clickTag("evo_view_apply_scale_button")
        driver.waitForTag("scale_item_q1")
        assertFalse(web.asksBefore(WayOut.RELOAD), "nothing is left to lose")
    }
}

class DesktopWindowCloseTest : WindowCloseScenarios(DesktopApp())

class WebTabCloseTest : TabCloseScenarios(WebApp())
