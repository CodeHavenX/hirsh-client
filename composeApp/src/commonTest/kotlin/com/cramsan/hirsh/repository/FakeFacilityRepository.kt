package com.cramsan.hirsh.repository

import com.cramsan.hirsh.model.Bed
import com.cramsan.hirsh.model.BedStatus
import com.cramsan.hirsh.model.ClinicalService
import com.cramsan.hirsh.model.ServiceDetails
import com.cramsan.hirsh.network.ApiError
import com.cramsan.hirsh.network.ApiException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/** The backend is [remoteServices] and [remoteBeds]; the flows only show them once loaded, like the real one. */
class FakeFacilityRepository(
    var remoteServices: List<ClinicalService> = emptyList(),
    var remoteBeds: Map<String, List<Bed>> = emptyMap(),
) : FacilityRepository {
    override val services = MutableStateFlow<List<ClinicalService>>(emptyList())
    override val beds = MutableStateFlow<Map<String, List<Bed>>>(emptyMap())

    var loadFailure: Exception? = null
    var writeFailure: ApiError? = null
    val updates = mutableListOf<Pair<String, ServiceDetails>>()

    /** Creating this bed fails with the given error. */
    var rejectedBed: Pair<String, ApiError>? = null

    override suspend fun refresh() {
        loadFailure?.let { throw it }
        services.value = remoteServices
        beds.value = remoteBeds
    }

    override suspend fun refreshBeds(serviceId: String) {
        loadFailure?.let { throw it }
        beds.update { it + (serviceId to remoteBeds[serviceId].orEmpty()) }
    }

    override suspend fun addService(code: String, details: ServiceDetails) {
        failWrite()
        remoteServices = remoteServices + ClinicalService("new", code, details, active = true)
        remoteBeds = remoteBeds + ("new" to emptyList())
        refresh()
    }

    override suspend fun updateService(id: String, details: ServiceDetails) {
        failWrite()
        updates += id to details
    }

    override suspend fun setServiceActive(id: String, active: Boolean) {
        failWrite()
        remoteServices = remoteServices.map { if (it.id == id) it.copy(active = active) else it }
        refresh()
    }

    override suspend fun addBed(serviceId: String, number: String) {
        rejectedBed?.let { (rejected, error) -> if (number == rejected) throw ApiException(error) }
        remoteBeds = remoteBeds + (serviceId to remoteBeds[serviceId].orEmpty() + Bed("bed-$number", number, BedStatus.AVAILABLE))
        refreshBeds(serviceId)
    }

    override suspend fun setBedStatus(serviceId: String, bedId: String, status: BedStatus) {
        failWrite()
        remoteBeds = remoteBeds + (serviceId to remoteBeds[serviceId].orEmpty().map { if (it.id == bedId) it.copy(status = status) else it })
        refreshBeds(serviceId)
    }

    private fun failWrite() {
        writeFailure?.let { throw ApiException(it) }
    }
}
