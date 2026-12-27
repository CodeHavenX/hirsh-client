package com.cramsan.hirsh.e2e.narrow

import java.awt.Window
import javax.swing.SwingUtilities
import kotlin.concurrent.thread

private const val WIDTH = 700

/** The app in a window too narrow for the menu to stay open beside the page. */
fun main() {
    thread(isDaemon = true) {
        // Compose gives the window its own size once it is up, so a size set too early is lost.
        while (true) {
            SwingUtilities.invokeLater {
                Window.getWindows().filter { it.isShowing && it.width != WIDTH }.forEach { it.setSize(WIDTH, it.height) }
            }
            Thread.sleep(200)
        }
    }
    com.cramsan.hirsh.e2e.main()
}
