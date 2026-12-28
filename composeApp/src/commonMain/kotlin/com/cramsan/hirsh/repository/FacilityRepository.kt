package com.cramsan.hirsh.repository

import com.cramsan.hirsh.model.Bed
import com.cramsan.hirsh.model.BedStatus
import com.cramsan.hirsh.model.ClinicalService
import com.cramsan.hirsh.model.ServiceDetails
import com.cramsan.hirsh.network.dto.BedBoardBed
import com.cramsan.hirsh.network.dto.BedBoardResponse
import com.cramsan.hirsh.network.dto.CreateBedRequest
import com.cramsan.hirsh.network.dto.CreateServiceRequest
import com.cramsan.hirsh.network.dto.PatchBedStatusRequest
import com.cramsan.hirsh.network.dto.PatchServiceRequest
import com.cramsan.hirsh.network.dto.ServiceResponse
import com.cramsan.hirsh.network.dto.toDomain
import com.cramsan.hirsh.network.dto.toDto
import com.cramsan.hirsh.network.getAllPages
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.patch
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.contentType
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** The hospital's services and beds, for administrators. The admission form reads them through [AdmissionCatalogRepository]. */
interface FacilityRepository {
    /** Every service, inactive ones included. */
    val services: StateFlow<List<ClinicalService>>

    /** Beds by service id, in number order. A service is missing until its beds have been loaded. */
    val beds: StateFlow<Map<String, List<Bed>>>

    /** Loads [services] and all their [beds]; see [PatientRepository.refresh] for why callers trigger this explicitly. */
    suspend fun refresh()

    /** Reloads one service's [beds]. */
    suspend fun refreshBeds(serviceId: String)

    suspend fun addService(code: String, details: ServiceDetails)

    /** Saves [details] over [id]'s; only changed fields are sent. */
    suspend fun updateService(id: String, details: ServiceDetails)

    suspend fun setServiceActive(id: String, active: Boolean)

    /** A new bed is available. It can't be renamed or removed afterwards. */
    suspend fun addBed(serviceId: String, number: String)

    /** Refused for an occupied bed, and to make one occupied: see [BedStatus]. */
    suspend fun setBedStatus(serviceId: String, bedId: String, status: BedStatus)
}

/** Every mutation writes its result back into the flows, so an open list shows it without a reload. */
class KtorFacilityRepository(
    private val httpClient: HttpClient,
) : FacilityRepository {

    private val _services = MutableStateFlow<List<ClinicalService>>(emptyList())
    override val services: StateFlow<List<ClinicalService>> = _services.asStateFlow()

    private val _beds = MutableStateFlow<Map<String, List<Bed>>>(emptyMap())
    override val beds: StateFlow<Map<String, List<Bed>>> = _beds.asStateFlow()

    override suspend fun refresh() = coroutineScope {
        val services = httpClient.getAllPages<ServiceResponse>("/api/v1/clinical-services").map { it.toDomain() }
        // The service list doesn't carry bed counts, so each service's beds are their own request.
        val beds = services.map { async { it.id to loadBeds(it.id) } }.awaitAll().toMap()
        _beds.value = beds
        _services.value = services
    }

    override suspend fun refreshBeds(serviceId: String) = setBeds(serviceId, loadBeds(serviceId))

    override suspend fun addService(code: String, details: ServiceDetails) {
        val created = httpClient.post("/api/v1/clinical-services") {
            contentType(ContentType.Application.Json)
            setBody(
                CreateServiceRequest(
                    code = code,
                    name = details.name,
                    type = details.type.toDto(),
                    physicalLocation = details.location.ifEmpty { null },
                    bedCapacity = details.bedCapacity,
                ),
            )
        }.body<ServiceResponse>().toDomain()
        setBeds(created.id, emptyList())
        _services.update { list -> (list + created).inNameOrder() }
    }

    override suspend fun updateService(id: String, details: ServiceDetails) {
        val current = _services.value.find { it.id == id }?.details
        fun <T> changed(value: (ServiceDetails) -> T): T? = value(details).takeIf { current == null || it != value(current) }
        val request = PatchServiceRequest(
            name = changed { it.name },
            type = changed { it.type.toDto() },
            physicalLocation = changed { it.location },
            bedCapacity = changed { it.bedCapacity },
        )
        if (request != PatchServiceRequest()) patchService(id, request)
    }

    override suspend fun setServiceActive(id: String, active: Boolean) = patchService(id, PatchServiceRequest(active = active))

    override suspend fun addBed(serviceId: String, number: String) {
        val created = httpClient.post("/api/v1/clinical-services/$serviceId/beds") {
            contentType(ContentType.Application.Json)
            setBody(CreateBedRequest(number))
        }.body<BedBoardBed>().toDomain()
        _beds.update { it + (serviceId to (it[serviceId].orEmpty() + created).inNumberOrder()) }
    }

    override suspend fun setBedStatus(serviceId: String, bedId: String, status: BedStatus) {
        val updated = httpClient.patch("/api/v1/beds/$bedId") {
            contentType(ContentType.Application.Json)
            setBody(PatchBedStatusRequest(status.toDto()))
        }.body<BedBoardBed>().toDomain()
        _beds.update { all -> all + (serviceId to all[serviceId].orEmpty().map { if (it.id == bedId) updated else it }) }
    }

    private suspend fun patchService(id: String, request: PatchServiceRequest) {
        val updated = httpClient.patch("/api/v1/clinical-services/$id") {
            contentType(ContentType.Application.Json)
            setBody(request)
        }.body<ServiceResponse>().toDomain()
        _services.update { list -> list.map { if (it.id == id) updated else it }.inNameOrder() }
    }

    private suspend fun loadBeds(serviceId: String): List<Bed> =
        httpClient.get("/api/v1/clinical-services/$serviceId/beds").body<BedBoardResponse>().beds.map { it.toDomain() }.inNumberOrder()

    private fun setBeds(serviceId: String, beds: List<Bed>) = _beds.update { it + (serviceId to beds) }
}

/** As the server lists them, so that no row moves when the list is loaded again. */
private fun List<ClinicalService>.inNameOrder(): List<ClinicalService> = sortedBy { it.details.name.lowercase() }

/** 2 before 10; numbers that aren't plain digits, like "A-12", go last in text order. */
private fun List<Bed>.inNumberOrder(): List<Bed> = sortedWith(compareBy({ it.number.toIntOrNull() ?: Int.MAX_VALUE }, { it.number }))
