package com.cramsan.hirsh.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.nio.charset.Charset
import java.nio.file.Files
import java.nio.file.Path

/**
 * An administrator sets the address for every user of the machine through the `HISS_SERVER_URL`
 * environment variable or [managedFile]; otherwise each user's own choice is kept in [savedFile].
 * See "Pointing the app at a server" in the README.
 */
class DesktopServerAddressStore(
    private val managedFile: Path = defaultManagedFile(),
    private val savedFile: Path = Path.of(System.getProperty("user.home"), ".hiss", "server-url.txt"),
    private val environment: (String) -> String? = System::getenv,
    private val isInstalled: Boolean = System.getProperty("jpackage.app-path") != null,
) : ServerAddressStore {

    override fun managed(): String? = environment("HISS_SERVER_URL")?.ifBlank { null } ?: read(managedFile)

    override fun saved(): String? = read(savedFile)

    /** Only when run from the source tree: an installed app has no server on its own machine to assume. */
    override fun default(): String? = if (isInstalled) null else ApiConfig.BASE_URL

    override suspend fun save(address: String): Unit = withContext(Dispatchers.IO) {
        Files.createDirectories(savedFile.parent)
        Files.writeString(savedFile, address)
    }

    private fun read(file: Path): String? = try {
        if (Files.exists(file)) decode(Files.readAllBytes(file)).trim().ifEmpty { null } else null
    } catch (e: IOException) {
        null
    }

    /** Windows PowerShell and Notepad may save as UTF-16 or start the file with a byte order mark. */
    private fun decode(bytes: ByteArray): String {
        val charset: Charset = if (bytes.size >= 2 && bytes[0] == UTF16_LE_MARK && bytes[1] == UTF16_LE_MARK_END) {
            Charsets.UTF_16
        } else {
            Charsets.UTF_8
        }
        return String(bytes, charset).removePrefix("\uFEFF")
    }

    private companion object {
        const val UTF16_LE_MARK = 0xFF.toByte()
        const val UTF16_LE_MARK_END = 0xFE.toByte()

        fun defaultManagedFile(): Path {
            val os = System.getProperty("os.name").lowercase()
            val directory = when {
                "windows" in os -> Path.of(System.getenv("ProgramData") ?: "C:\\ProgramData", "HISS")
                "mac" in os -> Path.of("/Library/Application Support/HISS")
                else -> Path.of("/etc/hiss")
            }
            return directory.resolve("server-url.txt")
        }
    }
}
