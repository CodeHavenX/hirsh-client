package com.cramsan.hirsh.e2e

import com.cramsan.hirsh.TEST_SERVER
import com.cramsan.hirsh.model.AllergyType
import com.cramsan.hirsh.model.AppliedScale
import com.cramsan.hirsh.model.BedRef
import com.cramsan.hirsh.model.BedStatus
import com.cramsan.hirsh.model.DiagnosticoCie10
import com.cramsan.hirsh.model.DischargeCondition
import com.cramsan.hirsh.model.DischargeDetails
import com.cramsan.hirsh.model.DischargeType
import com.cramsan.hirsh.model.DocumentType
import com.cramsan.hirsh.model.Drug
import com.cramsan.hirsh.model.Evolucion
import com.cramsan.hirsh.model.EvolucionResultado
import com.cramsan.hirsh.model.HcSectionKey
import com.cramsan.hirsh.model.HistoriaClinica
import com.cramsan.hirsh.model.Patient
import com.cramsan.hirsh.model.Prescripcion
import com.cramsan.hirsh.model.Pronostico
import com.cramsan.hirsh.model.ServiceRef
import com.cramsan.hirsh.model.Severity
import com.cramsan.hirsh.model.Sex
import com.cramsan.hirsh.model.UserRef
import com.cramsan.hirsh.model.Vitals
import com.cramsan.hirsh.network.ApiException
import com.cramsan.hirsh.network.XSRF_TOKEN_COOKIE
import com.cramsan.hirsh.network.XsrfHeaderPlugin
import com.cramsan.hirsh.network.dto.LoginRequest
import com.cramsan.hirsh.network.installApiErrorValidator
import com.cramsan.hirsh.repository.KtorAccountRepository
import com.cramsan.hirsh.repository.KtorAuthRepository
import com.cramsan.hirsh.repository.KtorClinicalNoteRepository
import com.cramsan.hirsh.repository.KtorDrugRepository
import com.cramsan.hirsh.repository.KtorEpisodeRepository
import com.cramsan.hirsh.repository.KtorFacilityRepository
import com.cramsan.hirsh.repository.KtorIcd10Repository
import com.cramsan.hirsh.repository.KtorPatientRepository
import com.cramsan.hirsh.repository.KtorScaleRepository
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.engine.cio.CIO
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.cookies.HttpCookies
import io.ktor.client.plugins.defaultRequest
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.patch
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.request.url
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import java.util.Base64

/** The roles the backend comes with, by their code there. */
enum class StaffRole { SYSTEM_ADMIN, ATTENDING_PHYSICIAN, RESIDENT, NURSING, PSYCHOLOGIST, AUDITOR }

data class StaffAccount(val id: String, val username: String, val password: String)

data class PatientOnServer(val id: String, val fullName: String, val medicalRecordNumber: String, val documentNumber: String)

data class ServiceOnServer(val id: String, val code: String, val name: String)

data class BedOnServer(val id: String, val number: String, val service: ServiceOnServer)

data class StayOnServer(val id: String, val patient: PatientOnServer, val serviceName: String, val bedNumber: String)

/**
 * Prepares what a test starts from directly on the server, so that the test only clicks through
 * what it is about. Everything is new and named after a number of its own, so tests never compete
 * for a bed or find each other's patients.
 */
object ServerFixtures {

    /** An account that has already replaced its temporary password. Signing also takes [canSign]'s license. */
    fun account(role: StaffRole, canSign: Boolean = false): StaffAccount {
        val new = accountWithTemporaryPassword(role, canSign)
        val chosen = new.copy(password = "Defin1tiva-${new.username}")
        runBlocking { signedIn(new.username, new.password) { KtorAuthRepository(it).changePassword(new.password, chosen.password) } }
        return chosen
    }

    /** An account as an administrator leaves it: its password still has to be replaced. */
    fun accountWithTemporaryPassword(role: StaffRole, canSign: Boolean = false): StaffAccount = runBlocking {
        val number = uniqueNumber()
        val username = "e2e$number"
        val temporary = "Temp0ral-$number"
        val id = asAdmin { client ->
            client.postJson(
                "/api/v1/users",
                buildJsonObject {
                    put("username", username)
                    put("temporaryPassword", temporary)
                    put("firstName", "Cuenta")
                    put("lastName", "E2E $number")
                    put("documentNumber", number)
                    if (canSign) put("medicalLicense", "CMP-$number")
                    putJsonArray("roleAssignments") { add(buildJsonObject { put("roleCode", role.name) }) }
                },
            ).string("id")
        }
        StaffAccount(id, username, temporary)
    }

    /** [account] with the temporary password an administrator's reset gives it. */
    fun resetPassword(account: StaffAccount): StaffAccount = runBlocking {
        account.copy(password = asAdmin { KtorAccountRepository(it).resetPassword(account.id) })
    }

    fun patient(lastName: String = "E2E"): PatientOnServer = runBlocking { asAdmin { newPatient(it, lastName) } }

    /** Opens the record of [patient] so many [times], each of which the server logs as an access. */
    fun visits(patient: PatientOnServer, times: Int) = runBlocking {
        asAdmin { client -> repeat(times) { client.get("/api/v1/patients/${patient.id}") } }
    }

    /** One for all stays: the app only lists the first 100 services. */
    private val sharedService by lazy { runBlocking { asAdmin { newService(it) } } }

    /** A service with no beds. */
    fun emptyService(): ServiceOnServer = runBlocking { asAdmin { newService(it) } }

    /** For what happens to a service itself. Anything else can do with the shared one. */
    fun deactivate(service: ServiceOnServer) = runBlocking {
        asAdmin { KtorFacilityRepository(it).setServiceActive(service.id, false) }
    }

    /** A bed of [service], or of the one all stays share. */
    fun bed(service: ServiceOnServer = sharedService, number: String = uniqueNumber(), status: BedStatus = BedStatus.AVAILABLE): BedOnServer =
        runBlocking {
            asAdmin { client ->
                val id = client.postJson("/api/v1/clinical-services/${service.id}/beds", buildJsonObject { put("number", number) }).string("id")
                if (status != BedStatus.AVAILABLE) KtorFacilityRepository(client).setBedStatus(service.id, id, status)
                BedOnServer(id, number, service)
            }
        }

    /** An active stay of a new patient, in a bed of its own unless given one. */
    fun stay(bed: BedOnServer = bed()): StayOnServer = runBlocking {
        asAdmin { client ->
            val patient = newPatient(client)
            val me = client.get("/api/v1/auth/me").body<JsonObject>()
            val stay = KtorEpisodeRepository(client).addHospitalization(
                patient.id,
                ServiceRef(bed.service.id, bed.service.name),
                BedRef(bed.id, bed.number),
                UserRef(me.string("id"), me.string("username")),
                "Ingreso de prueba",
            )
            StayOnServer(stay.id, patient, bed.service.name, bed.number)
        }
    }

    /** Refused while the stay has unsigned notes. */
    fun discharge(stay: StayOnServer) = runBlocking {
        asAdmin { client ->
            val episodes = KtorEpisodeRepository(client)
            val version = checkNotNull(episodes.getHospitalization(stay.patient.id, stay.id).first()).jpaVersion
            val diagnosis = KtorIcd10Repository(client).search("F32").first().code
            episodes.discharge(stay.id, DischargeDetails(DischargeType.MEDICAL, DischargeCondition.IMPROVED, diagnosis), version)
        }
    }

    /** A note written by [author], or by the administrator; not signed. Returns its id. */
    fun unsignedNote(stay: StayOnServer, subjective: String, author: StaffAccount? = null): String = runBlocking {
        val write: suspend (HttpClient) -> String = { client ->
            KtorClinicalNoteRepository(client).addEvolucion(stay.id, note(subjective)).id
        }
        if (author == null) asAdmin(write) else signedIn(author.username, author.password, write)
    }

    /** Signing it starts a treatment with the first drug found for [drug], if given. Returns its id. */
    fun signedNote(stay: StayOnServer, subjective: String, author: StaffAccount, drug: String? = null): String = runBlocking {
        signedIn(author.username, author.password) { client ->
            val notes = KtorClinicalNoteRepository(client)
            val prescribed = drug?.let { KtorDrugRepository(client).search(it).first() }
            notes.addEvolucion(stay.id, note(subjective, prescribed)).id.also { notes.signEvolucion(stay.id, it) }
        }
    }

    /** The PHQ-9, applied by the administrator on [noteId]. */
    fun appliedScale(stay: StayOnServer, noteId: String) = runBlocking {
        asAdmin { client ->
            val scales = KtorScaleRepository(client)
            val phq9 = scales.getScales().single { it.code == "PHQ-9" }
            scales.applyScale(stay.id, noteId, phq9.id, (1..9).associate { "q$it" to 1 }, null).id
        }
    }

    /** One the patient's record lists as a medication, unless [type] says otherwise. */
    fun allergy(
        patient: PatientOnServer,
        description: String,
        type: AllergyType = AllergyType.MEDICATION,
        severity: Severity? = null,
    ): Unit = runBlocking {
        asAdmin { KtorPatientRepository(it).addAllergy(patient.id, type, description, severity, observations = "") }
    }

    /** Changes only [fields] of the patient, as another person would from another computer. */
    fun changePatient(patient: PatientOnServer, vararg fields: Pair<String, String>) = runBlocking {
        asAdmin { it.patchJson("/api/v1/patients/${patient.id}", fields.toMap()) }
    }

    /** Changes only [fields] of the patient's one allergy. */
    fun changeAllergy(patient: PatientOnServer, vararg fields: Pair<String, String>) = runBlocking {
        val allergy = patientNow(patient).allergies.single()
        asAdmin { it.patchJson("/api/v1/patients/${patient.id}/allergies/${allergy.id}", fields.toMap()) }
    }

    /** What the server has now. */
    fun patientNow(patient: PatientOnServer): Patient = runBlocking {
        asAdmin { checkNotNull(KtorPatientRepository(it).getPatient(patient.id).first()) }
    }

    /** Writes a section of the Historia Clinica over whatever is there, as another person would from another computer. */
    fun saveHistoriaClinicaSection(stay: StayOnServer, key: HcSectionKey, data: Any) = runBlocking {
        asAdmin { KtorClinicalNoteRepository(it).saveHistoriaClinicaSection(stay.id, key, data) }
    }

    /** What the server has now. */
    fun historiaClinica(stay: StayOnServer): HistoriaClinica = runBlocking {
        asAdmin { KtorClinicalNoteRepository(it).getHistoriaClinica(stay.id).first() }
    }

    /** Every section with a form must be saved. */
    fun signHistoriaClinica(stay: StayOnServer, signer: StaffAccount) = runBlocking {
        signedIn(signer.username, signer.password) { KtorClinicalNoteRepository(it).signHistoriaClinica(stay.id) }
    }

    fun notes(stay: StayOnServer): List<Evolucion> = runBlocking {
        asAdmin { KtorClinicalNoteRepository(it).getEvoluciones(stay.id).first() }
    }

    /** Newest first. */
    fun appliedScales(stay: StayOnServer): List<AppliedScale> = runBlocking {
        asAdmin { KtorScaleRepository(it).getAppliedScales(stay.id).first() }
    }

    fun deactivate(account: StaffAccount) = runBlocking { asAdmin { KtorAccountRepository(it).deactivate(account.id) } }

    /**
     * Ends the sessions [account] has open, as the server itself does after half an hour without use. The
     * API can't end another session, so this signs out with that session's own cookie.
     */
    fun endSessions(account: StaffAccount) = runBlocking {
        val open = signedIn(account.username, account.password) { client ->
            client.get("/api/v1/auth/sessions").body<JsonObject>().getValue("content").jsonArray.map { it.jsonObject.string("sessionId") }
        }
        HttpClient(CIO).use { client ->
            open.forEach { id ->
                val cookie = Base64.getEncoder().encodeToString(id.encodeToByteArray())
                val response = client.post("$TEST_SERVER/api/v1/auth/logout") {
                    header(HttpHeaders.Cookie, "JSESSIONID=$cookie; SESSION=$cookie; $XSRF_TOKEN_COOKIE=any")
                    header("X-XSRF-TOKEN", "any")
                }
                check(id in response.bodyAsText()) { "The session was not ended: ${response.status}" }
            }
        }
    }

    fun canSignIn(username: String, password: String): Boolean = runBlocking {
        try {
            signedIn(username, password) { true }
        } catch (e: ApiException) {
            false
        }
    }

    private suspend fun newService(client: HttpClient): ServiceOnServer {
        val number = uniqueNumber()
        val service = client.postJson(
            "/api/v1/clinical-services",
            buildJsonObject {
                put("code", "E2E-$number")
                put("name", "Servicio $number")
                put("type", "INPATIENT")
            },
        )
        return ServiceOnServer(service.string("id"), service.string("code"), service.string("name"))
    }

    private suspend fun newPatient(client: HttpClient, lastName: String = "E2E"): PatientOnServer {
        val number = uniqueNumber()
        val patient = KtorPatientRepository(client).addPatient(
            medicalRecordNumber = "HC-E2E-$number",
            firstName = "Paciente",
            lastName = lastName,
            secondLastName = number,
            documentType = DocumentType.NID,
            documentNumber = number,
            birthDate = "12/04/1991",
            phone = "555-0100",
            sex = Sex.FEMALE,
            bloodType = "",
        )
        return PatientOnServer(patient.id, patient.fullName, patient.medicalRecordNumber, number)
    }

    private fun note(subjective: String, drug: Drug? = null) = Evolucion(
        id = "",
        fecha = "",
        hora = "",
        medico = "",
        vitals = Vitals(pa = "", fc = "", fr = "", temp = "", satO2 = "", fio2 = ""),
        diagnosticos = listOf(DiagnosticoCie10("", "Episodio depresivo")),
        subjective = subjective,
        objective = "Afecto aplanado.",
        assessment = "",
        plan = "",
        rx = "",
        pronostico = Pronostico.entries.first(),
        resultado = EvolucionResultado.entries.first(),
        examenes = emptyList(),
        examenesObs = "",
        prescripciones = listOfNotNull(drug).map {
            Prescripcion(it.id, it.displayName, "50 mg", "Cada 24 h", it.route, duration = "", instructions = "")
        },
    )

    private suspend fun <T> asAdmin(block: suspend (HttpClient) -> T): T =
        signedIn(System.getenv("HIRSH_ADMIN_USERNAME")!!, System.getenv("HIRSH_ADMIN_PASSWORD")!!, block)

    private suspend fun <T> signedIn(username: String, password: String, block: suspend (HttpClient) -> T): T =
        HttpClient(CIO) {
            install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) }
            install(HttpCookies)
            install(XsrfHeaderPlugin)
            installApiErrorValidator(onUnauthorized = {})
            defaultRequest { url(TEST_SERVER) }
        }.use { client ->
            client.post("/api/v1/auth/login") {
                contentType(ContentType.Application.Json)
                setBody(LoginRequest(username, password))
            }
            block(client)
        }

    private suspend fun HttpClient.postJson(path: String, body: JsonObject): JsonObject = post(path) {
        contentType(ContentType.Application.Json)
        setBody(body)
    }.body()

    private suspend fun HttpClient.patchJson(path: String, fields: Map<String, String>) {
        patch(path) {
            contentType(ContentType.Application.Json)
            setBody(fields)
        }
    }

    private fun JsonObject.string(key: String): String = getValue(key).jsonPrimitive.content

    /** Eight digits, as a national identity document has. */
    private fun uniqueNumber(): String = (System.nanoTime() / 1_000).toString().takeLast(8)
}
