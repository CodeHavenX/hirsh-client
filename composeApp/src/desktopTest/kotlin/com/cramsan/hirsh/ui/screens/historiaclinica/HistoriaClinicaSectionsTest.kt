package com.cramsan.hirsh.ui.screens.historiaclinica

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.runDesktopComposeUiTest
import com.cramsan.hirsh.model.Hospitalizacion
import com.cramsan.hirsh.model.ServiceRef
import com.cramsan.hirsh.model.Session
import com.cramsan.hirsh.model.UserRef
import com.cramsan.hirsh.repository.InMemoryClinicalNoteRepository
import com.cramsan.hirsh.repository.InMemoryEpisodeRepository
import com.cramsan.hirsh.repository.InMemoryPatientRepository
import com.cramsan.hirsh.repository.PdfExportRepository
import com.cramsan.hirsh.repository.PdfExportTarget
import com.cramsan.hirsh.repository.PdfFile
import com.cramsan.hirsh.repository.SessionRepository
import com.cramsan.hirsh.ui.forms.LeaveGuard
import com.cramsan.hirsh.ui.theme.HirshTheme
import com.cramsan.hirsh.util.DefaultClock
import com.cramsan.hirsh.util.FileSaver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test

private object NoSession : SessionRepository {
    override val session = MutableStateFlow<Session?>(null)
    override val isRestoring = MutableStateFlow(false)
    override suspend fun restore() = Unit
    override suspend fun login(username: String, password: String): Result<Session> = error("not used by this test")
    override suspend fun logout() = error("not used by this test")
    override fun forceLogout() = error("not used by this test")
}

private object NoPdfs : PdfExportRepository, FileSaver {
    override suspend fun export(target: PdfExportTarget): PdfFile = error("not used by this test")
    override suspend fun save(filename: String, bytes: ByteArray): String = error("not used by this test")
}

/** Opening another section drops what isn't saved in the open one, so it asks first, as closing the page does. */
@OptIn(ExperimentalTestApi::class, ExperimentalCoroutinesApi::class)
class HistoriaClinicaSectionsTest {

    private val episodes = InMemoryEpisodeRepository(DefaultClock())
    private val patients = InMemoryPatientRepository()

    @BeforeTest
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    /** A stay of its own, whose Historia Clinica is still empty. */
    private fun newStay(): Hospitalizacion = runBlocking {
        val patient = patients.patients.value.first { patient ->
            episodes.getHospitalizations(patient.id).first().none { it.endDate == null }
        }
        episodes.addHospitalization(patient.id, ServiceRef("svc", "Psiquiatria"), null, UserRef("usr", "Anita Patel"), null)
    }

    private fun onTheFirstSection(steps: ComposeUiTest.() -> Unit) = runDesktopComposeUiTest(width = 1280, height = 800) {
        val stay = newStay()
        val viewModel = HistoriaClinicaViewModel(
            patients, episodes, InMemoryClinicalNoteRepository(DefaultClock()), NoSession, NoPdfs, NoPdfs,
        )
        val guard = LeaveGuard()
        setContent {
            HirshTheme { HistoriaClinicaScreen(stay.patientId, stay.id, onClose = {}, leaveGuard = guard, viewModel = viewModel) }
        }
        waitForTag("hc_field_edad")
        steps()
    }

    private fun ComposeUiTest.waitForTag(tag: String) =
        waitUntil(timeoutMillis = 5_000) { onAllNodes(hasTestTag(tag)).fetchSemanticsNodes().isNotEmpty() }

    private fun ComposeUiTest.click(tag: String) {
        waitForTag(tag)
        onNodeWithTag(tag).performClick()
        waitForIdle()
    }

    @Test
    fun `opening another section asks before dropping what isn't saved`() = onTheFirstSection {
        onNodeWithTag("hc_field_edad").performTextInput("34")
        waitForIdle()

        click("hc_nav_MOTIVO_INGRESO")
        click("leave_cancel_button")
        onNodeWithTag("hc_field_edad").assertTextContains("34")

        click("hc_nav_MOTIVO_INGRESO")
        click("leave_confirm_button")
        waitForTag("hc_motivo_option_riesgoSuicida")
        onNodeWithTag("leave_confirm_button").assertDoesNotExist()
    }

    @Test
    fun `an untouched section is left without asking, and the open one can't be left for itself`() = onTheFirstSection {
        click("hc_nav_MOTIVO_INGRESO")
        waitForTag("hc_motivo_option_riesgoSuicida")
        click("hc_nav_FILIACION")
        onNodeWithTag("hc_field_edad").performTextInput("34")
        waitForIdle()

        click("hc_nav_FILIACION")

        onNodeWithTag("leave_confirm_button").assertDoesNotExist()
        onNodeWithTag("hc_field_edad").assertTextContains("34")
    }
}
