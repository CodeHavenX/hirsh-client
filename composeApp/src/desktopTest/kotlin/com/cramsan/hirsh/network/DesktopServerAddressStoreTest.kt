package com.cramsan.hirsh.network

import kotlinx.coroutines.test.runTest
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class DesktopServerAddressStoreTest {

    private val directory = Files.createTempDirectory("hiss-server")
    private val managedFile = directory.resolve("managed.txt")

    @AfterTest
    fun tearDown() {
        directory.toFile().deleteRecursively()
    }

    private fun store(environment: String? = null, isInstalled: Boolean = true) = DesktopServerAddressStore(
        managedFile = managedFile,
        savedFile = directory.resolve("user").resolve("server-url.txt"),
        environment = { name -> environment.takeIf { name == "HISS_SERVER_URL" } },
        isInstalled = isInstalled,
    )

    @Test
    fun `an installed app knows no server until told, while a development run uses the local one`() {
        assertNull(store().managed())
        assertNull(store().saved())
        assertNull(store().default())
        assertEquals(ApiConfig.BASE_URL, store(isInstalled = false).default())
    }

    @Test
    fun `the user's choice is still there on the next launch`() = runTest {
        store().save("https://one")
        store().save("https://two")

        assertEquals("https://two", store().saved())
    }

    @Test
    fun `the environment variable wins over the file`() {
        Files.writeString(managedFile, "https://file\n")

        assertEquals("https://file", store().managed())
        assertEquals("https://file", store(environment = " ").managed())
        assertEquals("https://env", store(environment = "https://env").managed())
    }

    @Test
    fun `files written by Windows tools are understood`() {
        Files.write(managedFile, "\uFEFFhttps://utf8\r\n".toByteArray(Charsets.UTF_8))
        assertEquals("https://utf8", store().managed())

        Files.write(managedFile, "\uFEFFhttps://utf16\r\n".toByteArray(Charsets.UTF_16LE))
        assertEquals("https://utf16", store().managed())
    }
}
