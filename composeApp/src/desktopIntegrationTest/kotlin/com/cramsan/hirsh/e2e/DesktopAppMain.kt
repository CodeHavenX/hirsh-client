package com.cramsan.hirsh.e2e

import java.awt.Component
import java.awt.Container
import java.awt.Frame
import java.awt.Window
import java.awt.event.KeyEvent
import java.awt.event.WindowEvent
import java.nio.file.Files
import java.nio.file.Path
import javax.swing.SwingUtilities
import kotlin.concurrent.thread

/**
 * The app's own entry point, once [ServerConnection] is saved as the server chosen on this machine, the
 * way the app itself saves it. `DesktopAppProcess` gives each launch an empty home directory, and only
 * a [LAUNCH_REQUEST] changes that.
 */
fun main() {
    val home = Path.of(System.getProperty("user.home"))
    val request = home.resolveSibling(LAUNCH_REQUEST)
    if (Files.exists(request)) {
        Files.readString(request).ifEmpty { null }?.let { System.setProperty("user.home", it) }
        Files.delete(request)
        // Run from the source tree, the app would take a server on this machine for granted.
        System.setProperty("jpackage.app-path", "installed")
    } else {
        val chosen = home.resolve(".hiss").resolve("server-url.txt")
        Files.createDirectories(chosen.parent)
        Files.writeString(chosen, ServerConnection.ADDRESS)
    }
    answerRequests(home)
    Runtime.getRuntime().addShutdownHook(thread(start = false) { Files.createFile(home.resolve(EXITED)) })
    com.cramsan.hirsh.main()
}

/**
 * The file next to the app's home directory that says how to start: with the home of an earlier launch,
 * if it names one, or else with no server chosen.
 */
const val LAUNCH_REQUEST = "launch-request"

/** The file in the app's home directory that [DesktopApp.closeWindow] makes. */
const val CLOSE_WINDOW_REQUEST = "close-window"

/** The file in the app's home directory that [DesktopApp.pressEnter] makes. */
const val PRESS_ENTER_REQUEST = "press-enter"

/** The file that says the app is exiting. */
const val EXITED = "exited"

private fun answerRequests(home: Path) = thread(isDaemon = true) {
    while (true) {
        if (Files.deleteIfExists(home.resolve(CLOSE_WINDOW_REQUEST))) {
            onWindow { it.dispatchEvent(WindowEvent(it, WindowEvent.WINDOW_CLOSING)) }
        }
        if (Files.deleteIfExists(home.resolve(PRESS_ENTER_REQUEST))) {
            onWindow { window ->
                val target = window.inputTarget() ?: window
                listOf(KeyEvent.KEY_PRESSED, KeyEvent.KEY_RELEASED).forEach { event ->
                    window.toolkit.systemEventQueue.postEvent(
                        KeyEvent(target, event, System.currentTimeMillis(), 0, KeyEvent.VK_ENTER, '\n'),
                    )
                }
            }
        }
        Thread.sleep(100)
    }
}

private fun onWindow(action: (Window) -> Unit) = SwingUtilities.invokeLater {
    Window.getWindows().filter { it is Frame && it.isShowing }.forEach(action)
}

/** What Compose takes its input from, found the way cmp-bridge finds it. */
private fun Component.inputTarget(): Component? =
    (this as? Container)?.components?.firstNotNullOfOrNull { it.inputTarget() } ?: takeIf { it.mouseListeners.isNotEmpty() }

// `DesktopAppProcess` can only be told which class to start, so each other size has one.

object PhoneDesktopApp {
    @JvmStatic
    fun main(args: Array<String>) = runAt(ScreenSize.PHONE)
}

object TabletDesktopApp {
    @JvmStatic
    fun main(args: Array<String>) = runAt(ScreenSize.TABLET)
}

fun mainClassFor(size: ScreenSize): String = when (size) {
    ScreenSize.PHONE -> PhoneDesktopApp::class.java.name
    ScreenSize.TABLET -> TabletDesktopApp::class.java.name
    ScreenSize.DESKTOP -> "com.cramsan.hirsh.e2e.DesktopAppMainKt"
}

private fun runAt(size: ScreenSize) {
    thread(isDaemon = true) {
        // Compose gives the window its own size once it is up, so a size set too early is lost.
        while (true) {
            SwingUtilities.invokeLater {
                Window.getWindows().filter { it.isShowing && it.width != size.width }.forEach { it.setSize(size.width, size.height) }
            }
            Thread.sleep(200)
        }
    }
    main()
}
