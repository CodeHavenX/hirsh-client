package com.cramsan.hirsh.ui.forms

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.use
import com.cramsan.hirsh.ui.components.FormTextField
import com.cramsan.hirsh.ui.theme.HirshTheme
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val VIEWPORT = 300
private const val FRAME_NANOS = 16_000_000L

/** A form taller than its window: "top" starts in view, "bottom" 1000px further down. */
class RevealWhenInvalidTest {

    private val scroll = ScrollState(0)
    private var errors by mutableStateOf(FormErrors<String>())
    private var showForm by mutableStateOf(true)
    private var time = 0L

    private fun withForm(block: (ImageComposeScene) -> Unit) = ImageComposeScene(width = 400, height = VIEWPORT) {
        HirshTheme {
            Column(modifier = Modifier.verticalScroll(scroll)) {
                if (showForm) {
                    listOf("top", "bottom").forEach { field ->
                        FormTextField("", {}, error = errors[field], modifier = Modifier.revealWhenInvalid(errors, field))
                        Spacer(Modifier.height(1000.dp))
                    }
                }
            }
        }
    }.use(block)

    private fun ImageComposeScene.settle() = repeat(120) {
        time += FRAME_NANOS
        render(time)
    }

    @Test
    fun `a refused submit scrolls to the first invalid field, every time`() = withForm { scene ->
        scene.settle()
        assertEquals(0, scroll.value)

        errors = errors.refused(mapOf("bottom" to "mal"))
        scene.settle()
        val revealed = scroll.value
        assertTrue(revealed in 1000 - VIEWPORT..1100, "scrolled to $revealed")

        errors = errors.refused(mapOf("top" to "mal", "bottom" to "mal"))
        scene.settle()
        assertEquals(0, scroll.value)
    }

    @Test
    fun `a field that appears together with its error is revealed too`() {
        showForm = false
        withForm { scene ->
            scene.settle()

            showForm = true
            errors = errors.refused(mapOf("bottom" to "mal"))
            scene.settle()

            assertTrue(scroll.value >= 1000 - VIEWPORT, "scrolled to ${scroll.value}")
        }
    }
}
