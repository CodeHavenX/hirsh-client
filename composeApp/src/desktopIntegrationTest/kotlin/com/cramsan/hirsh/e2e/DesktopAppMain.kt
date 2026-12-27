package com.cramsan.hirsh.e2e

import java.awt.Window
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
    com.cramsan.hirsh.main()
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
