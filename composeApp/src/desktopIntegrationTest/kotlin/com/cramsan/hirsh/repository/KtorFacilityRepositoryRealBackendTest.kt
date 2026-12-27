package com.cramsan.hirsh.repository

import com.cramsan.hirsh.model.Bed
import com.cramsan.hirsh.model.BedStatus
import com.cramsan.hirsh.model.ServiceDetails
import com.cramsan.hirsh.model.ServiceType
import com.cramsan.hirsh.network.ApiConfig
import com.cramsan.hirsh.network.ApiError
import com.cramsan.hirsh.network.ApiException
import com.cramsan.hirsh.network.XsrfHeaderPlugin
import com.cramsan.hirsh.network.dto.LoginRequest
import com.cramsan.hirsh.network.installApiErrorValidator
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.engine.cio.CIO
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.cookies.HttpCookies
import io.ktor.client.plugins.defaultRequest
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import java.net.HttpURLConnection
import java.net.URI
import kotlin.random.Random
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs

/**
 * [KtorFacilityRepository] against a real backend: every write an administrator can make, and the
 * refusals the screens explain. Skips like [KtorAdmissionCatalogRepositoryRealBackendTest].
 */
class KtorFacilityRepositoryRealBackendTest {

    private val username: String? = System.getenv("HIRSH_ADMIN_USERNAME")
    private val password: String? = System.getenv("HIRSH_ADMIN_PASSWORD")
    private val suffix = Random.nextInt(100_000, 999_999).toString()

    @Before
    fun checkBackendReachable() {
        val reachable = try {
            (URI("${ApiConfig.BASE_URL}/actuator/health").toURL().openConnection() as HttpURLConnection)
                .apply {
                    connectTimeout = 2000
                    readTimeout = 2000
                }
                .responseCode
            true
        } catch (e: Exception) {
            false
        }
        assumeTrue("No backend reachable at ${ApiConfig.BASE_URL}", reachable)
        assumeTrue("HIRSH_ADMIN_USERNAME/HIRSH_ADMIN_PASSWORD are not set", username != null && password != null)
    }

    private val client = HttpClient(CIO) {
        install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true; isLenient = true }) }
        install(HttpCookies)
        install(XsrfHeaderPlugin)
        installApiErrorValidator(onUnauthorized = {})
        defaultRequest { url(ApiConfig.BASE_URL) }
    }

    private suspend fun postJson(path: String, body: JsonObject): JsonObject = client.post(path) {
        contentType(ContentType.Application.Json)
        setBody(body)
    }.body()

    private suspend fun assertConflict(block: suspend () -> Unit) {
        assertIs<ApiError.Conflict>(assertFailsWith<ApiException> { block() }.error)
    }

    @Test
    fun managesAServiceAndItsBeds() = runTest {
        client.post("/api/v1/auth/login") {
            contentType(ContentType.Application.Json)
            setBody(LoginRequest(username!!, password!!))
        }
        val repository = KtorFacilityRepository(client)
        val code = "FAC-$suffix"
        val details = ServiceDetails("Servicio $suffix", ServiceType.ICU, "Pabellon 2", 8)
        fun saved() = repository.services.value.single { it.code == code }

        repository.addService(code, details)
        val id = saved().id
        assertConflict { repository.addService(code, details) }

        val edited = ServiceDetails("Servicio $suffix B", ServiceType.OTHER, "", 10)
        repository.updateService(id, edited)
        repository.setServiceActive(id, false)
        repository.refresh()
        assertEquals(edited, saved().details)
        assertEquals(false, saved().active)
        repository.setServiceActive(id, true)

        listOf("10", "2", "A-1").forEach { repository.addBed(id, it) }
        assertConflict { repository.addBed(id, "2") }
        fun bed(number: String): Bed = repository.beds.value.getValue(id).single { it.number == number }
        repository.setBedStatus(id, bed("10").id, BedStatus.RESERVED)
        repository.setBedStatus(id, bed("A-1").id, BedStatus.MAINTENANCE)
        admitInto(id, bed("2").id)

        repository.refreshBeds(id)
        assertEquals(
            listOf("2" to BedStatus.OCCUPIED, "10" to BedStatus.RESERVED, "A-1" to BedStatus.MAINTENANCE),
            repository.beds.value.getValue(id).map { it.number to it.status },
        )
        assertEquals("Cama Ocupada", bed("2").occupant?.patientName)
        assertConflict { repository.setBedStatus(id, bed("2").id, BedStatus.AVAILABLE) }
    }

    private suspend fun admitInto(serviceId: String, bedId: String) {
        val physician = postJson(
            "/api/v1/users",
            buildJsonObject {
                put("username", "fac$suffix")
                put("temporaryPassword", "Temp0ral-$suffix")
                put("firstName", "Medica")
                put("lastName", "Camas")
                put("documentNumber", "7$suffix")
                putJsonArray("roleAssignments") { add(buildJsonObject { put("roleCode", "ATTENDING_PHYSICIAN") }) }
            },
        )
        val patient = postJson(
            "/api/v1/patients",
            buildJsonObject {
                put("medicalRecordNumber", "HC-FAC-$suffix")
                put("documentType", "NID")
                put("documentNumber", "8$suffix")
                put("firstName", "Cama")
                put("lastName", "Ocupada")
                put("birthDate", "1990-01-01")
                put("sex", "F")
            },
        )
        postJson(
            "/api/v1/episodes",
            buildJsonObject {
                put("patientId", patient.string("id"))
                put("episodeType", "INPATIENT")
                put("attendingPhysicianId", physician.string("id"))
                put("serviceId", serviceId)
                put("bedId", bedId)
            },
        )
    }

    private fun JsonObject.string(key: String): String = getValue(key).jsonPrimitive.content
}
