package com.cramsan.hirsh.network

import kotlinx.coroutines.test.runTest
import java.nio.file.Files
import java.nio.file.attribute.PosixFilePermissions
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class FileSessionCookieStoreTest {

    private val home = Files.createTempDirectory("hiss-store").also { it.toFile().deleteOnExit() }
    private val file = home.resolve(".hiss").resolve("session.json")
    private val store = FileSessionCookieStore(file)

    @Test
    fun `writes replace each other and clear removes the file`() = runTest {
        assertNull(store.read())
        store.write("one")
        store.write("two")
        assertEquals("two", store.read())
        assertEquals(1, Files.list(file.parent).use { it.count() })

        store.clear()

        assertNull(store.read())
        home.toFile().deleteRecursively()
    }

    @Test
    fun `only the owner can read the file`() = runTest {
        if ("posix" !in file.fileSystem.supportedFileAttributeViews()) return@runTest

        store.write("secret")

        assertEquals("rw-------", PosixFilePermissions.toString(Files.getPosixFilePermissions(file)))
        home.toFile().deleteRecursively()
    }
}
