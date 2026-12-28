package com.cramsan.hirsh.ui.screens.scaleapply

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.navigationevent.DirectNavigationEventInput
import androidx.navigationevent.NavigationEventDispatcher
import androidx.navigationevent.NavigationEventDispatcherOwner
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import com.cramsan.hirsh.model.AppliedScale
import com.cramsan.hirsh.model.Evolucion
import com.cramsan.hirsh.model.EvolucionResultado
import com.cramsan.hirsh.model.Hospitalizacion
import com.cramsan.hirsh.model.Pronostico
import com.cramsan.hirsh.model.ScaleDefinition
import com.cramsan.hirsh.model.ScaleOption
import com.cramsan.hirsh.model.ScaleQuestion
import com.cramsan.hirsh.model.ScaleScore
import com.cramsan.hirsh.model.ScaleSummary
import com.cramsan.hirsh.model.ServiceRef
import com.cramsan.hirsh.model.UserRef
import com.cramsan.hirsh.model.Vitals
import com.cramsan.hirsh.repository.InMemoryClinicalNoteRepository
import com.cramsan.hirsh.repository.InMemoryEpisodeRepository
import com.cramsan.hirsh.repository.InMemoryPatientRepository
import com.cramsan.hirsh.repository.ScaleRepository
import com.cramsan.hirsh.ui.forms.LeaveGuard
import com.cramsan.hirsh.ui.theme.HirshTheme
import com.cramsan.hirsh.util.DefaultClock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** Two, as "Cambiar escala" only shows when there is another to change to. */
private object TwoScales : ScaleRepository {
    override suspend fun getScales() = listOf(ScaleSummary("a", "A", "Escala A", null), ScaleSummary("b", "B", "Escala B", null))
    override suspend fun getScale(scaleId: String) =
        ScaleDefinition(scaleId, scaleId, scaleId, null, null, listOf(ScaleQuestion("q1", "Item", listOf(ScaleOption(1, "Si")))))
    override suspend fun previewScore(scaleId: String, answers: Map<String, Int>) = ScaleScore(1.0, null, null, raisesSuicideAlert = false)
    override suspend fun applyScale(
        hospId: String,
        documentId: String,
        scaleId: String,
        answers: Map<String, Int>,
        observations: String?,
    ): AppliedScale = error("not used by this test")
    override fun getAppliedScales(hospId: String) = error("not used by this test")
}

/** The ways out of a half-answered scale that the live tests can't drive: Esc, and changing to another scale. */
@OptIn(ExperimentalTestApi::class, ExperimentalCoroutinesApi::class)
class LeavingAScaleTest {

    private val episodes = InMemoryEpisodeRepository(DefaultClock())
    private val patients = InMemoryPatientRepository()
    private val notes = InMemoryClinicalNoteRepository(DefaultClock())
    private var timesClosed = 0

    /** Stands in for the Esc key and Android's back button, which only a real window listens to. */
    private val systemBack = DirectNavigationEventInput()
    private val backDispatcher = object : NavigationEventDispatcherOwner {
        override val navigationEventDispatcher = NavigationEventDispatcher().apply { addInput(systemBack) }
    }

    @BeforeTest
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private fun newStay(): Hospitalizacion = runBlocking {
        val patient = patients.patients.value.first { patient ->
            episodes.getHospitalizations(patient.id).first().none { it.endDate == null }
        }
        episodes.addHospitalization(patient.id, ServiceRef("svc", "Psiquiatria"), null, UserRef("usr", "Anita Patel"), null)
    }

    private fun newNote(stay: Hospitalizacion): Evolucion = runBlocking {
        notes.addEvolucion(
            stay.id,
            Evolucion(
                id = "", fecha = "", hora = "", medico = "", vitals = Vitals("", "", "", "", "", ""), diagnosticos = emptyList(),
                subjective = "", objective = "", assessment = "", plan = "", rx = "", pronostico = Pronostico.FAVORABLE,
                resultado = EvolucionResultado.FAVORABLE, examenes = emptyList(), examenesObs = "",
            ),
        )
    }

    private fun onAnAnsweredScale(steps: ComposeUiTest.() -> Unit) = runDesktopComposeUiTest(width = 1280, height = 800) {
        val stay = newStay()
        val note = newNote(stay)
        val viewModel = ApplyScaleViewModel(patients, episodes, notes, TwoScales)
        val guard = LeaveGuard()
        setContent {
            CompositionLocalProvider(LocalNavigationEventDispatcherOwner provides backDispatcher) {
                HirshTheme {
                    ApplyScaleScreen(
                        stay.patientId, stay.id, note.id,
                        onClose = { timesClosed++ }, onSaved = {}, leaveGuard = guard, viewModel = viewModel,
                    )
                }
            }
        }
        click("scale_pick_A")
        click("scale_option_q1_1")
        steps()
    }

    private fun ComposeUiTest.click(tag: String) {
        waitUntil(timeoutMillis = 5_000) { onAllNodes(hasTestTag(tag)).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithTag(tag).performClick()
        waitForIdle()
    }

    @Test
    fun `Esc asks before dropping the answers`() = onAnAnsweredScale {
        runOnUiThread { systemBack.backCompleted() }
        click("leave_cancel_button")
        assertEquals(0, timesClosed)
        onNodeWithText("1/1 items").assertExists()

        runOnUiThread { systemBack.backCompleted() }
        click("leave_confirm_button")
        assertEquals(1, timesClosed)
    }

    @Test
    fun `changing to another scale asks before dropping the answers, and not when there are none`() = onAnAnsweredScale {
        click("scale_change_button")
        click("leave_cancel_button")
        onNodeWithText("1/1 items").assertExists()

        click("scale_change_button")
        click("leave_confirm_button")
        click("scale_pick_B")
        onNodeWithText("0/1 items").assertExists()
        click("scale_change_button")
        onNodeWithTag("scale_pick_A").assertExists()
    }
}
