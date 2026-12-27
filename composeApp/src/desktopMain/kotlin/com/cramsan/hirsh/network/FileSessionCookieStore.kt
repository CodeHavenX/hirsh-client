package com.cramsan.hirsh.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption

/**
 * Keeps the cookies in a file under the user's home directory. [Files.createTempFile] creates files
 * only their owner can read (0600) on Linux/macOS, and the move keeps that mode; on Windows the file
 * inherits the user profile's own access list.
 */
class FileSessionCookieStore(
    private val file: Path = Path.of(System.getProperty("user.home"), ".hiss", "session.json"),
) : SessionCookieStore {

    override suspend fun read(): String? = withContext(Dispatchers.IO) {
        if (Files.exists(file)) Files.readString(file) else null
    }

    override suspend fun write(value: String): Unit = withContext(Dispatchers.IO) {
        Files.createDirectories(file.parent)
        val temp = Files.createTempFile(file.parent, "session", ".tmp")
        try {
            Files.writeString(temp, value)
            Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING)
        } finally {
            Files.deleteIfExists(temp)
        }
    }

    override suspend fun clear(): Unit = withContext(Dispatchers.IO) {
        Files.deleteIfExists(file)
    }
}
