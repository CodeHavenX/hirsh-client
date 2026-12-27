package com.cramsan.hirsh.e2e

import java.nio.file.Files
import java.nio.file.Path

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
