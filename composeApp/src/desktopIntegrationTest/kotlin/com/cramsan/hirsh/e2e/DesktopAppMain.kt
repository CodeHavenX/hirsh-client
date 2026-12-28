package com.cramsan.hirsh.e2e

import java.awt.Frame
import java.awt.Window
import java.awt.event.WindowEvent
import java.nio.file.Files
import java.nio.file.Path
import javax.swing.SwingUtilities
import kotlin.concurrent.thread

/**
 * The app's own entry point, once [ServerConnection] is saved as the server chosen on this machine, the
 * way the app itself saves it. `DesktopAppProcess` gives each launch an empty home directory.
 */
fun main() {
    val chosen = Path.of(System.getProperty("user.home"), ".hiss", "server-url.txt")
    Files.createDirectories(chosen.parent)
    Files.writeString(chosen, ServerConnection.ADDRESS)
    closeWindowOnRequest()
    Runtime.getRuntime().addShutdownHook(thread(start = false) { Files.createFile(chosen.parent.resolveSibling(EXITED)) })
    com.cramsan.hirsh.main()
}

/** The file in the app's home directory that [DesktopApp.closeWindow] makes. */
const val CLOSE_WINDOW_REQUEST = "close-window"

/** The file that says the app is exiting. */
const val EXITED = "exited"

private fun closeWindowOnRequest() = thread(isDaemon = true) {
    val request = Path.of(System.getProperty("user.home"), CLOSE_WINDOW_REQUEST)
    while (true) {
        if (Files.deleteIfExists(request)) {
            SwingUtilities.invokeLater {
                Window.getWindows().filter { it is Frame && it.isShowing }.forEach { it.dispatchEvent(WindowEvent(it, WindowEvent.WINDOW_CLOSING)) }
            }
        }
        Thread.sleep(100)
    }
}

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
