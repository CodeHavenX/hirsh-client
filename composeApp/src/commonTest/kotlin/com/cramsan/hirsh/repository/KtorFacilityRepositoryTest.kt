package com.cramsan.hirsh.repository

import com.cramsan.hirsh.model.Bed
import com.cramsan.hirsh.model.BedOccupant
import com.cramsan.hirsh.model.BedStatus
import com.cramsan.hirsh.model.ServiceDetails
import com.cramsan.hirsh.model.ServiceType
import com.cramsan.hirsh.network.installApiErrorValidator
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.OutgoingContent
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant

private const val PSIQUIATRIA =
    """{"id": "s1", "code": "UHSMA", "name": "Psiquiatria", "type": "INPATIENT", "physicalLocation": "Pabellon 2", "bedCapacity": 8, "active": true}"""
private const val EMERGENCIA =
    """{"id": "s2", "code": "EMERG", "name": "Emergencia", "type": "EMERGENCY", "physicalLocation": null, "bedCapacity": null, "active": false}"""
private const val BEDS = """
    {"beds": [
      {"id": "b10", "number": "10", "status": "AVAILABLE", "currentOccupant": null},
      {"id": "ba", "number": "A-1", "status": "RESERVED", "currentOccupant": null},
      {"id": "b2", "number": "2", "status": "OCCUPIED", "currentOccupant": {
        "episodeId": "e1", "patientId": "p1", "patientFullName": "Maria Gonzalez", "medicalRecordNumber": "HC-1",
        "assignmentDate": "2026-05-28T10:00:00-05:00"}}
    ]}
"""

class KtorFacilityRepositoryTest {

    /** "METHOD path body" of every write. */
    private val writes = mutableListOf<String>()
    private val writeResponses = ArrayDeque<String>()

    private val repository = KtorFacilityRepository(
        HttpClient(
            MockEngine { request ->
                val path = request.url.encodedPath
                val body = when {
                    request.method.value != "GET" -> {
                        val sent = (request.body as OutgoingContent.ByteArrayContent).bytes().decodeToString()
                        writes += "${request.method.value} $path $sent"
                        writeResponses.removeFirst()
                    }
                    path == "/api/v1/clinical-services" ->
                        """{"content": [$PSIQUIATRIA, $EMERGENCIA], "page": {"number": 0, "size": 100, "totalElements": 2, "totalPages": 1}}"""
                    path == "/api/v1/clinical-services/s1/beds" -> BEDS
                    else -> """{"beds": []}"""
                }
                respond(body, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
            },
        ) {
            install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) }
            installApiErrorValidator(onUnauthorized = {})
        },
    )

    @Test
    fun `refresh loads every service and its beds in number order`() = runTest {
        repository.refresh()

        val (psychiatry, emergency) = repository.services.value
        assertEquals(ServiceDetails("Psiquiatria", ServiceType.INPATIENT, "Pabellon 2", 8), psychiatry.details)
        assertEquals(ServiceDetails("Emergencia", ServiceType.EMERGENCY), emergency.details)
        assertEquals(false, emergency.active)
        assertEquals(
            listOf(
                Bed("b2", "2", BedStatus.OCCUPIED, BedOccupant("Maria Gonzalez", Instant.parse("2026-05-28T15:00:00Z"))),
                Bed("b10", "10", BedStatus.AVAILABLE),
                Bed("ba", "A-1", BedStatus.RESERVED),
            ),
            repository.beds.value["s1"],
        )
        assertEquals(emptyList(), repository.beds.value["s2"])
    }

    @Test
    fun `a new service leaves out what was not filled in and joins the list`() = runTest {
        repository.refresh()
        writeResponses += """{"id": "s3", "code": "PED", "name": "Pediatria", "type": "INPATIENT", "active": true}"""

        repository.addService("PED", ServiceDetails("Pediatria", ServiceType.INPATIENT))

        assertEquals(
            listOf("""POST /api/v1/clinical-services {"code":"PED","name":"Pediatria","type":"INPATIENT"}"""),
            writes,
        )
        assertEquals(listOf("EMERG", "PED", "UHSMA"), repository.services.value.map { it.code })
        assertEquals(emptyList(), repository.beds.value["s3"])
    }

    @Test
    fun `an edit sends only what changed and nothing when nothing did`() = runTest {
        repository.refresh()
        val details = repository.services.value.first().details

        repository.updateService("s1", details)
        assertEquals(emptyList(), writes)

        writeResponses += PSIQUIATRIA.replace("Pabellon 2", "")
        repository.updateService("s1", details.copy(location = ""))

        assertEquals(listOf("""PATCH /api/v1/clinical-services/s1 {"physicalLocation":""}"""), writes)
        assertEquals("", repository.services.value.single { it.id == "s1" }.details.location)
    }

    @Test
    fun `a renamed service moves to where the server lists it`() = runTest {
        repository.refresh()
        writeResponses += EMERGENCIA.replace("Emergencia", "Urgencias")

        repository.updateService("s2", ServiceDetails("Urgencias", ServiceType.EMERGENCY))

        assertEquals(listOf("Psiquiatria", "Urgencias"), repository.services.value.map { it.details.name })
    }

    @Test
    fun `deactivating a service updates it in place`() = runTest {
        repository.refresh()
        writeResponses += PSIQUIATRIA.replace("true", "false")

        repository.setServiceActive("s1", false)

        assertEquals(listOf("""PATCH /api/v1/clinical-services/s1 {"active":false}"""), writes)
        assertEquals(listOf(false, false), repository.services.value.map { it.active })
    }

    @Test
    fun `adding a bed and changing its status show in the loaded beds`() = runTest {
        repository.refresh()
        writeResponses += """{"id": "b3", "number": "3", "status": "AVAILABLE"}"""
        writeResponses += """{"id": "b3", "number": "3", "status": "MAINTENANCE"}"""

        repository.addBed("s1", "3")
        assertEquals(listOf("2", "3", "10", "A-1"), repository.beds.value["s1"]?.map { it.number })
        repository.setBedStatus("s1", "b3", BedStatus.MAINTENANCE)

        assertEquals(Bed("b3", "3", BedStatus.MAINTENANCE), repository.beds.value["s1"]?.get(1))
        assertEquals(
            listOf(
                """POST /api/v1/clinical-services/s1/beds {"number":"3"}""",
                """PATCH /api/v1/beds/b3 {"status":"MAINTENANCE"}""",
            ),
            writes,
        )
    }
}
