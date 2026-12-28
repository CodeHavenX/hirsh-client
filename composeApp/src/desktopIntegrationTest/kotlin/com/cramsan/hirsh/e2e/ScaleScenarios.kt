package com.cramsan.hirsh.e2e

import com.cramsan.cmpbridge.HierarchyNode
import com.cramsan.cmpbridge.find
import com.cramsan.hirsh.e2e.ScreenSize.PHONE
import com.cramsan.hirsh.e2e.ScreenSize.TABLET
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private const val ITEM_ERROR = "Elige una respuesta"

/** Section 4.8 of `docs/user-journeys.md`. */
abstract class ScaleScenarios(app: AppUnderTest) : LiveScenarios(app) {

    /** SCALE-3 and SCALE-4 */
    @Test
    fun aScaleIsOnlySavedOnceItIsCompleteAndReviewed() {
        val stay = ServerFixtures.stay()
        val note = ServerFixtures.unsignedNote(stay, "Refiere ideas de muerte.")
        driver.loginAsAdmin()
        driver.openNewScale(stay, note)
        driver.clickTag("scale_option_q1_2")
        driver.clickTag("scale_save_button")
        driver.waitForTag("scale_error")
        val unanswered = (1..9).filter { checkNotNull(driver.getHierarchy().find("scale_item_q$it")).containsText(ITEM_ERROR) }
        assertEquals((2..9).toList(), unanswered)

        answerPhq9(suicidalThoughts = true)
        driver.waitUntil { it.showsTotal("17") }
        assertFalse(driver.getHierarchy().containsText(ITEM_ERROR))
        driver.clickTag("scale_save_button")
        driver.clickTag("scale_alert_dismiss_button")
        driver.waitUntil { !it.containsTag("scale_alert_dismiss_button") }
        assertTrue(driver.getHierarchy().containsText("9/9 items"), "the answers must be kept")
        assertTrue(driver.getHierarchy().showsTotal("17"))
        assertEquals(emptyList(), ServerFixtures.appliedScales(stay))

        driver.clickTag("scale_option_q9_0")
        driver.waitUntil { it.showsTotal("16") && !it.containsTag("scale_suicide_alert") }
        driver.clickTag("scale_save_button")
        driver.waitForTag("evo_view_print_button")
        val saved = ServerFixtures.appliedScales(stay).single()
        assertEquals(16.0, saved.score.total)
        assertFalse(saved.score.raisesSuicideAlert)
    }

    /** SCALE-5: from 9 points, with an alert, to 16 without. */
    @Test
    fun applyingAScaleTwiceShowsHowItChanged() {
        val stay = ServerFixtures.stay()
        val note = ServerFixtures.unsignedNote(stay, "Nota con dos escalas.")
        val first = ServerFixtures.appliedScale(stay, note)
        driver.loginAsAdmin()
        driver.openNewScale(stay, note)
        answerPhq9(suicidalThoughts = false)
        driver.clickTag("scale_save_button")
        driver.waitForTag("evo_view_print_button")
        driver.clickTag("encounter_close_button")
        driver.waitForTag("hosp_new_evolucion_button")
        assertShowsBoth(stay, first)

        // Again from the server, instead of what the app remembers.
        driver.openOnlyStay(stay.patient)
        assertShowsBoth(stay, first)
    }

    private fun assertShowsBoth(stay: StayOnServer, first: String) {
        val second = ServerFixtures.appliedScales(stay).first().id
        driver.waitUntil { it.containsTag("hosp_scale_$second") }
        val page = driver.getHierarchy()
        assertEquals(listOf("PHQ-9", "9", "›", "16"), checkNotNull(page.find("hosp_scale_series_PHQ-9")).leafTexts())
        val rows = listOf("hosp_scale_$second" to "16", "hosp_scale_$first" to "9")
        assertEquals(rows.map { it.first }, page.tagsWithPrefix("hosp_scale_").filter { tag -> rows.any { it.first == tag } })
        rows.forEach { (tag, points) ->
            // The whole row is one button, whose texts come as the lines of one.
            val lines = checkNotNull(page.find(tag)).leafTexts().flatMap { it.lines() }
            assertTrue(points in lines, "$tag must show $points: $lines")
            assertEquals(tag.endsWith(first), "Alerta riesgo suicida" in lines, "only the first raised the alert: $lines")
        }
    }

    private fun HierarchyNode.showsTotal(points: String) = find("scale_total")?.text == points
}

class DesktopScalesTest : ScaleScenarios(DesktopApp())

class DesktopTabletScalesTest : ScaleScenarios(DesktopApp(TABLET))

class DesktopPhoneScalesTest : ScaleScenarios(DesktopApp(PHONE))

class WebScalesTest : ScaleScenarios(WebApp())

class WebTabletScalesTest : ScaleScenarios(WebApp(TABLET))

class WebPhoneScalesTest : ScaleScenarios(WebApp(PHONE))
