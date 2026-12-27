package com.cramsan.hirsh.ui.navigation

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.use
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.swing.Swing
import kotlin.test.Test
import kotlin.test.assertEquals

private val STAY_BUTTON = Offset(250f, 50f)
private val CLOSE_BUTTON = Offset(50f, 50f)

/** Clicks through pages the way someone in a hurry does: as soon as the next one can be seen. */
class PageNavHostTest {

    private val viewModels = object : ViewModelStoreOwner {
        override val viewModelStore = ViewModelStore()
    }
    private lateinit var navController: NavHostController
    private var clicksOnStay = 0
    private var frame = 0

    /** A page filling the window, as every screen of the app does, with one button at [button]. */
    @Composable
    private fun Page(button: Offset, onClick: () -> Unit) = Surface(modifier = Modifier.fillMaxSize()) {
        Box(Modifier.offset((button.x - 20).dp, (button.y - 20).dp).size(40.dp).clickable(onClick = onClick))
    }

    private fun ImageComposeScene.renderFrames(count: Int) = repeat(count) { render(frame++ * 16_000_000L) }

    private fun ImageComposeScene.click(position: Offset) {
        sendPointerEvent(PointerEventType.Move, position)
        sendPointerEvent(PointerEventType.Press, position)
        sendPointerEvent(PointerEventType.Release, position)
        renderFrames(5)
    }

    /** Navigation insists on running on the UI thread. */
    private fun onTheNote(steps: ImageComposeScene.() -> Unit) = runBlocking(Dispatchers.Swing) { openNote(steps) }

    private fun openNote(steps: ImageComposeScene.() -> Unit) = ImageComposeScene(width = 300, height = 300) {
        CompositionLocalProvider(LocalViewModelStoreOwner provides viewModels) {
            navController = rememberNavController()
            PageNavHost(navController, startDestination = "record") {
                composable("record") { Page(STAY_BUTTON) {} }
                composable("stay") { Page(STAY_BUTTON) { clicksOnStay++ } }
                composable("note") { Page(CLOSE_BUTTON) { navController.popBackStack() } }
            }
        }
    }.use { scene ->
        scene.renderFrames(5)
        navController.navigate("stay")
        scene.renderFrames(100)
        navController.navigate("note")
        scene.renderFrames(100)
        scene.steps()
    }

    @Test
    fun `the page returned to takes clicks as soon as it is back`() = onTheNote {
        click(CLOSE_BUTTON)
        click(STAY_BUTTON)

        assertEquals(1, clicksOnStay)
    }

    @Test
    fun `closing a page twice in a row goes back only once`() = onTheNote {
        click(CLOSE_BUTTON)
        click(CLOSE_BUTTON)

        assertEquals("stay", navController.currentDestination?.route)
    }
}
