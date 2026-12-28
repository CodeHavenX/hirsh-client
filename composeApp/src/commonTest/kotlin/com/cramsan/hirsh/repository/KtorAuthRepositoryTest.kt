package com.cramsan.hirsh.repository

import com.cramsan.hirsh.model.Permission
import com.cramsan.hirsh.model.can
import com.cramsan.hirsh.network.ApiError
import com.cramsan.hirsh.network.ApiException
import com.cramsan.hirsh.network.installApiErrorValidator
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlin.test.assertFailsWith
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Mirrors [com.cramsan.hirsh.network.ApiErrorMappingTest]'s `buildClient` -- a mock engine wrapped in the same plugin stack `KtorAuthRepository` actually runs behind (`installApiErrorValidator`), so a 401 is mapped by the real pipeline, not assumed. */
private fun clientRespondingWith(status: HttpStatusCode, body: String, contentType: Boolean = true): HttpClient {
    val engine = MockEngine {
        if (contentType) {
            respond(body, status, headersOf(HttpHeaders.ContentType, "application/json"))
        } else {
            respond(body, status)
        }
    }
    return HttpClient(engine) {
        install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) }
        installApiErrorValidator(onUnauthorized = {})
    }
}

class KtorAuthRepositoryTest {

    @Test
    fun `login success maps LoginResponse user's roles and permissions straight through`() = runTest {
        val body = """
            {"sessionId":"s1","userId":"u1","username":"atorres","sessionCreatedAt":"2026-01-01T00:00:00Z",
             "user":{"id":"u1","username":"atorres","fullName":"Ana Torres","roles":["PSYCHIATRIST"],"permissions":["PATIENT_READ"],
             "medicalLicense":"CMP-45821"}}
        """.trimIndent()
        val repository = KtorAuthRepository(clientRespondingWith(HttpStatusCode.OK, body))

        val session = repository.login("atorres", "S3cure-P4ssw0rd").getOrThrow()

        assertEquals("atorres", session.username)
        assertEquals("Ana Torres", session.displayName)
        assertEquals(listOf("PSYCHIATRIST"), session.roles)
        assertEquals("CMP-45821", session.medicalLicense)
        assertTrue(session.can(Permission.PATIENT_READ))
        assertFalse(session.can(Permission.USER_MANAGE))
    }

    @Test
    fun `whether the password must be changed is read, and is false on servers that don't tell`() = runTest {
        fun login(field: String) = """
            {"sessionId":"s1","userId":"u1","username":"ana","sessionCreatedAt":"2026-01-01T00:00:00Z",
             "user":{"id":"u1","username":"ana","fullName":"Ana Torres"$field}}
        """.trimIndent()
        fun me(field: String) = """{"id":"u1","username":"ana","fullName":"Ana Torres"$field}"""

        mapOf("" to false, ""","mustChangePassword":false""" to false, ""","mustChangePassword":true""" to true).forEach { (field, expected) ->
            val signedIn = KtorAuthRepository(clientRespondingWith(HttpStatusCode.OK, login(field))).login("ana", "S3cure").getOrThrow()
            val restored = KtorAuthRepository(clientRespondingWith(HttpStatusCode.OK, me(field))).restoreSession()
            assertEquals(expected, signedIn.mustChangePassword)
            assertEquals(expected, restored?.mustChangePassword)
        }
    }

    @Test
    fun `login does not invent a permission the response didn't actually grant`() = runTest {
        val body = """
            {"sessionId":"s1","userId":"u1","username":"admin","sessionCreatedAt":"2026-01-01T00:00:00Z",
             "user":{"id":"u1","username":"admin","fullName":"Admin","roles":["SYSTEM_ADMIN"],"permissions":["USER_MANAGE"]}}
        """.trimIndent()
        val repository = KtorAuthRepository(clientRespondingWith(HttpStatusCode.OK, body))

        val session = repository.login("admin", "whatever123").getOrThrow()

        assertTrue(session.can(Permission.USER_MANAGE))
        assertFalse(session.can(Permission.AUDIT_READ))
    }

    @Test
    fun `login with blank credentials fails without making a network call`() = runTest {
        var networkCalls = 0
        val engine = MockEngine {
            networkCalls++
            respond("{}", HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
        }
        val client = HttpClient(engine) {
            install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) }
            installApiErrorValidator(onUnauthorized = {})
        }
        val repository = KtorAuthRepository(client)

        val result = repository.login("", "x")

        assertTrue(result.isFailure)
        assertEquals(0, networkCalls)
    }

    @Test
    fun `login 401 maps to the generic invalid-credentials message, not the raw ApiException`() = runTest {
        val body = """{"type":"t","title":"Unauthorized","status":401,"detail":"Invalid credentials or no active session"}"""
        val repository = KtorAuthRepository(clientRespondingWith(HttpStatusCode.Unauthorized, body))

        val result = repository.login("atorres", "wrong-password")

        assertTrue(result.isFailure)
        assertEquals("Usuario o contrasena incorrectos", result.exceptionOrNull()?.message)
    }

    @Test
    fun `login without an answer fails instead of throwing`() = runTest {
        val repository = KtorAuthRepository(
            HttpClient(MockEngine { throw IOException("Connection refused") }) {
                install(ContentNegotiation) { json() }
            },
        )

        val result = repository.login("atorres", "S3cure-P4ssw0rd")

        assertEquals("Connection refused", result.exceptionOrNull()?.message)
    }

    @Test
    fun `restoreSession 200 maps MeResponse into a Session`() = runTest {
        val body = """{"id":"u1","username":"atorres","fullName":"Ana Torres","roles":["PSYCHIATRIST"],"permissions":[],"medicalLicense":"CMP-45821"}"""
        val repository = KtorAuthRepository(clientRespondingWith(HttpStatusCode.OK, body))

        val session = repository.restoreSession()

        assertEquals("atorres", session?.username)
        assertEquals("Ana Torres", session?.displayName)
        assertEquals("CMP-45821", session?.medicalLicense)
    }

    @Test
    fun `restoreSession 401 returns null instead of throwing`() = runTest {
        val repository = KtorAuthRepository(clientRespondingWith(HttpStatusCode.Unauthorized, "", contentType = false))

        assertNull(repository.restoreSession())
    }

    @Test
    fun `logout success does not throw`() = runTest {
        val repository = KtorAuthRepository(clientRespondingWith(HttpStatusCode.OK, """{"message":"Logged out"}"""))

        repository.logout()
    }

    @Test
    fun `logout without a session does not throw either`() = runTest {
        // The backend's own docs: "Calling it without a session is not an error."
        val repository = KtorAuthRepository(clientRespondingWith(HttpStatusCode.Unauthorized, "", contentType = false))

        repository.logout()
    }

    /** Answers `/me`, then [status] to the password change, whose request is kept in the returned list. */
    private fun passwordClient(status: HttpStatusCode, sent: MutableList<HttpRequestData>): HttpClient {
        val engine = MockEngine { request ->
            val json = headersOf(HttpHeaders.ContentType, "application/json")
            if (request.url.encodedPath == "/api/v1/auth/me") {
                respond("""{"id":"u1","username":"atorres","fullName":"Ana Torres"}""", HttpStatusCode.OK, json)
            } else {
                sent += request
                respond("", status)
            }
        }
        return HttpClient(engine) {
            install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) }
            installApiErrorValidator(onUnauthorized = {})
        }
    }

    @Test
    fun `changePassword puts both passwords on the signed-in user's own account`() = runTest {
        val sent = mutableListOf<HttpRequestData>()

        KtorAuthRepository(passwordClient(HttpStatusCode.NoContent, sent)).changePassword("old-one", "new-password")

        val request = sent.single()
        assertEquals(HttpMethod.Put, request.method)
        assertEquals("/api/v1/users/u1/password", request.url.encodedPath)
        assertEquals("""{"currentPassword":"old-one","newPassword":"new-password"}""", (request.body as TextContent).text)
    }

    @Test
    fun `changePassword surfaces a wrong current password as Forbidden`() = runTest {
        val repository = KtorAuthRepository(passwordClient(HttpStatusCode.Forbidden, mutableListOf()))

        val failure = assertFailsWith<ApiException> { repository.changePassword("wrong", "new-password") }

        assertEquals(ApiError.Forbidden, failure.error)
    }
}
