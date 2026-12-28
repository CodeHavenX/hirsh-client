package com.cramsan.hirsh.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.cramsan.hirsh.ui.theme.HirshTheme
import kotlin.test.Test
import kotlin.test.assertTrue

private const val PHONE = 400
private const val TABLET = 820
private const val DESKTOP = 1280

@OptIn(ExperimentalTestApi::class)
class NarrowLayoutTest {

    private fun ComposeUiTest.top(tag: String): Dp = onNodeWithTag(tag).getUnclippedBoundsInRoot().top

    private fun ComposeUiTest.assertWithin(tag: String, width: Int) {
        onNodeWithTag(tag).assertIsDisplayed()
        assertTrue(onNodeWithTag(tag).getUnclippedBoundsInRoot().right <= width.dp, "$tag must not go past the edge")
    }

    @Test
    fun `the encounter bar keeps its actions on screen at every width`() {
        listOf(PHONE, TABLET, DESKTOP).forEach { width ->
            runDesktopComposeUiTest(width = width, height = 800) {
                setContent {
                    HirshTheme {
                        EncounterTopBar(
                            title = "Historia Clinica · Jesus Alberto Mendoza Aguilar HC-00135",
                            onClose = {},
                            meta = { repeat(4) { Chip("Pendiente de firma · vence 30 Dec 2026") } },
                            actions = {
                                PrimaryButton("Firmar", onClick = {}, modifier = Modifier.testTag("sign"))
                                SecondaryButton("Descargar PDF", onClick = {}, modifier = Modifier.testTag("download"))
                                PrimaryButton("Imprimir", onClick = {}, modifier = Modifier.testTag("print"))
                            },
                        )
                    }
                }
                listOf("encounter_close_button", "sign", "download", "print").forEach { assertWithin(it, width) }
            }
        }
    }

    @Test
    fun `the halves of a page are stacked only where the width is narrow`() {
        listOf(PHONE to true, TABLET to false, DESKTOP to false).forEach { (width, stacked) ->
            runDesktopComposeUiTest(width = width, height = 800) {
                setContent {
                    TwoPanes(
                        first = { Text("Uno", modifier = Modifier.testTag("first")) },
                        second = { Text("Dos", modifier = Modifier.testTag("second")) },
                    )
                }
                assertTrue((top("second") > top("first")) == stacked, "at $width")
            }
        }
    }

    @Test
    fun `a table on a phone names every cell and leaves the unlabelled column out`() = runDesktopComposeUiTest(width = PHONE, height = 800) {
        val columns = listOf<DataTableColumn<String>>(
            DataTableColumn("Nombre") { Text(it) },
            DataTableColumn("Telefono") { Text("987 $it") },
            DataTableColumn("") { Text("›") },
        )
        setContent { Column { DataTable(columns, rows = listOf("Maria"), rowTestTag = { "row_$it" }) } }

        listOf("Nombre", "Maria", "Telefono", "987 Maria").forEach { onNodeWithText(it).assertIsDisplayed() }
        onNodeWithText("›").assertDoesNotExist()
        onNodeWithTag("row_Maria").assertIsDisplayed()
    }
}
