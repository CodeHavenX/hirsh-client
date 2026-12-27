package com.cramsan.hirsh.model

import kotlin.time.Instant

/** A hospital service, as an administrator manages it; [ServiceRef] is what the rest of the app needs of one. */
data class ClinicalService(
    val id: String,
    val code: String,
    val details: ServiceDetails,
    /** An inactive service can't be chosen for new admissions. */
    val active: Boolean,
)

/** What can be edited after a service is created -- its code can't. */
data class ServiceDetails(
    val name: String,
    val type: ServiceType,
    val location: String = "",
    /** Beds the service is licensed for: informative, unrelated to how many are registered. */
    val bedCapacity: Int? = null,
)

/** The backend's `ClinicalServiceType`. */
enum class ServiceType { INPATIENT, EMERGENCY, ICU, OUTPATIENT, OTHER }

fun ServiceType.toDisplayLabel(): String = when (this) {
    ServiceType.INPATIENT -> "Hospitalizacion"
    ServiceType.EMERGENCY -> "Emergencia"
    ServiceType.ICU -> "Cuidados intensivos"
    ServiceType.OUTPATIENT -> "Consulta externa"
    ServiceType.OTHER -> "Otro"
}

data class Bed(
    val id: String,
    val number: String,
    val status: BedStatus,
    /** Only for an [BedStatus.OCCUPIED] bed. */
    val occupant: BedOccupant? = null,
)

data class BedOccupant(val patientName: String, val since: Instant)

/** The backend's `BedStatus`. A bed becomes or stops being [OCCUPIED] only through admission, transfer or discharge. */
enum class BedStatus { AVAILABLE, OCCUPIED, RESERVED, MAINTENANCE }

fun BedStatus.toDisplayLabel(): String = when (this) {
    BedStatus.AVAILABLE -> "Disponible"
    BedStatus.OCCUPIED -> "Ocupada"
    BedStatus.RESERVED -> "Reservada"
    BedStatus.MAINTENANCE -> "Mantenimiento"
}
