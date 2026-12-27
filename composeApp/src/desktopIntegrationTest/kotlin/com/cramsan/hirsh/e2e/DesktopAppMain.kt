package com.cramsan.hirsh.e2e

import com.cramsan.hirsh.TEST_SERVER
import java.nio.file.Files
import java.nio.file.Path

/**
 * The app's own entry point, once [TEST_SERVER] is saved as the server chosen on this machine, the
 * way the app itself saves it. `DesktopAppProcess` gives each launch an empty home directory.
 */
fun main() {
    val chosen = Path.of(System.getProperty("user.home"), ".hiss", "server-url.txt")
    Files.createDirectories(chosen.parent)
    Files.writeString(chosen, TEST_SERVER)
    com.cramsan.hirsh.main()
}
