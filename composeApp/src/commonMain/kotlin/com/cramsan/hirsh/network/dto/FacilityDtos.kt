package com.cramsan.hirsh.network.dto

import com.cramsan.hirsh.model.Bed
import com.cramsan.hirsh.model.BedOccupant
import com.cramsan.hirsh.model.BedRef
import com.cramsan.hirsh.model.BedStatus
import com.cramsan.hirsh.model.ClinicalService
import com.cramsan.hirsh.model.ServiceDetails
import com.cramsan.hirsh.model.ServiceRef
import com.cramsan.hirsh.model.ServiceType
import kotlinx.serialization.Serializable
import kotlin.time.Instant

/** One entry of `GET /api/v1/clinical-services`, and what creating or patching one returns -- schema `ServiceResponse`. */
@Serializable
data class ServiceResponse(
    val id: String,
    val code: String,
    val name: String,
    val type: ServiceTypeDto,
    val physicalLocation: String? = null,
    val bedCapacity: Int? = null,
    val active: Boolean,
)

/** The backend's `ClinicalServiceType`. */
@Serializable
enum class ServiceTypeDto { INPATIENT, EMERGENCY, OUTPATIENT, ICU, OTHER }

/** Body of `POST /api/v1/clinical-services` -- schema `CreateServiceRequest`. */
@Serializable
data class CreateServiceRequest(
    val code: String,
    val name: String,
    val type: ServiceTypeDto,
    val physicalLocation: String? = null,
    val bedCapacity: Int? = null,
)

/** Body of `PATCH /api/v1/clinical-services/{serviceId}` -- schema `PatchServiceRequest`. A null field is left unchanged. */
@Serializable
data class PatchServiceRequest(
    val name: String? = null,
    val type: ServiceTypeDto? = null,
    val physicalLocation: String? = null,
    val bedCapacity: Int? = null,
    val active: Boolean? = null,
)

/** `GET /api/v1/clinical-services/{serviceId}/beds` -- schema `BedBoardResponse`; only its beds are read. */
@Serializable
data class BedBoardResponse(
    val beds: List<BedBoardBed> = emptyList(),
)

/** Schema `BedWithOccupant`. Also reads `BedResponse`, returned by creating or patching a bed, which has no occupant. */
@Serializable
data class BedBoardBed(
    val id: String,
    val number: String,
    val status: BedStatusDto,
    val currentOccupant: BedOccupantDto? = null,
)

/** Schema `BedOccupant`, trimmed to what the bed list shows. */
@Serializable
data class BedOccupantDto(val patientFullName: String, val assignmentDate: String)

/** The backend's `BedStatus`. */
@Serializable
enum class BedStatusDto { AVAILABLE, OCCUPIED, MAINTENANCE, RESERVED }

/** Body of `POST /api/v1/clinical-services/{serviceId}/beds` -- schema `CreateBedRequest`. */
@Serializable
data class CreateBedRequest(val number: String)

/** Body of `PATCH /api/v1/beds/{bedId}` -- schema `PatchBedStatusRequest`. */
@Serializable
data class PatchBedStatusRequest(val status: BedStatusDto)

fun ServiceResponse.toServiceRef(): ServiceRef = ServiceRef(id = id, name = name)

fun ServiceResponse.toDomain(): ClinicalService = ClinicalService(
    id = id,
    code = code,
    details = ServiceDetails(
        name = name,
        type = ServiceType.valueOf(type.name),
        location = physicalLocation.orEmpty(),
        bedCapacity = bedCapacity,
    ),
    active = active,
)

fun ServiceType.toDto(): ServiceTypeDto = ServiceTypeDto.valueOf(name)

fun BedBoardBed.toBedRef(): BedRef = BedRef(id = id, number = number)

fun BedBoardBed.toDomain(): Bed = Bed(
    id = id,
    number = number,
    status = BedStatus.valueOf(status.name),
    occupant = currentOccupant?.let { BedOccupant(it.patientFullName, Instant.parse(it.assignmentDate)) },
)

fun BedStatus.toDto(): BedStatusDto = BedStatusDto.valueOf(name)
