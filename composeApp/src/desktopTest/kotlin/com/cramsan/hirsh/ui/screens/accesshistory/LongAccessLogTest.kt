package com.cramsan.hirsh.ui.screens.accesshistory

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.runDesktopComposeUiTest
import com.cramsan.hirsh.model.AccessAction
import com.cramsan.hirsh.model.AccessLogEntry
import com.cramsan.hirsh.repository.InMemoryPatientRepository
import com.cramsan.hirsh.ui.screens.patienthistory.PatientHistoryScreenContent
import com.cramsan.hirsh.ui.screens.patienthistory.PatientHistoryUiState
import com.cramsan.hirsh.ui.theme.HirshTheme
import kotlin.test.Test

/** A full page of accesses is longer than any screen, and on a phone each takes several lines. */
@OptIn(ExperimentalTestApi::class)
class LongAccessLogTest {

    private val entries = (1..50).map { AccessLogEntry("e$it", "user-$it", AccessAction.RECORD_READ, "24 Sep 2026 · 11:05", "10.20.30.41", "patient-$it") }

    private fun assertScrollsToTheLast(page: @Composable () -> Unit) = listOf(400 to 800, 820 to 1024, 1280 to 800).forEach { (width, height) ->
        runDesktopComposeUiTest(width, height) {
            setContent { HirshTheme { page() } }
            onNodeWithTag("history_row_e50").assertIsNotDisplayed()
            onNodeWithTag("history_row_e50").performScrollTo().assertIsDisplayed()
        }
    }

    @Test
    fun `the history of one patient scrolls to its last access`() = assertScrollsToTheLast {
        PatientHistoryScreenContent(
            uiState = PatientHistoryUiState(
                isLoading = false, patient = InMemoryPatientRepository().patients.value.first(), entries = entries, totalEntries = 132,
            ),
            onBack = {},
        )
    }

    @Test
    fun `the history of all patients scrolls to its last access`() = assertScrollsToTheLast {
        AccessHistoryScreenContent(
            uiState = AccessHistoryUiState(isLoading = false, entries = entries, totalEntries = 132),
            actions = AccessHistoryActions(),
        )
    }
}
