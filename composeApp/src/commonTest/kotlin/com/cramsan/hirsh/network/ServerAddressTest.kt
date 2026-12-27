package com.cramsan.hirsh.network

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ServerAddressTest {

    @Test
    fun `a bare name or IP is tried over https first`() {
        assertEquals(listOf("https://hiss.local", "http://hiss.local"), serverCandidates(" hiss.local "))
        assertEquals(listOf("https://10.0.0.5:8080", "http://10.0.0.5:8080"), serverCandidates("10.0.0.5:8080"))
    }

    @Test
    fun `an explicit scheme is respected and a pasted page address is cut down to its server`() {
        assertEquals(listOf("http://hiss.local:81"), serverCandidates("http://hiss.local:81/patients?q=1#x"))
        assertEquals(listOf("https://hiss.local"), serverCandidates("HTTPS://hiss.local/"))
    }

    @Test
    fun `what is not a server address gives nothing to try`() {
        listOf("", "   ", "el servidor", "ftp://hiss.local", "http://").forEach { assertEquals(emptyList(), serverCandidates(it), it) }
        assertNull(serverOrigin("hiss.local"))
    }

    @Test
    fun `only plain http to another machine counts as unencrypted`() {
        assertTrue(isUnencrypted("http://10.0.0.5:8080"))
        assertFalse(isUnencrypted("https://hiss.local"))
        assertFalse(isUnencrypted("http://localhost:8080"))
    }
}
