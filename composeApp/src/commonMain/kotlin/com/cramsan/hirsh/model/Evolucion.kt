package com.cramsan.hirsh.model

/**
 * A single dated checkpoint within a hospitalizacion -- at least one per day. Field names
 * follow the prototype (`prototype/shared/data.js`) so the mapping from the real API
 * response, once it exists, stays obvious.
 */
data class Evolucion(
    val id: String,
    val fecha: String,
    val hora: String,
    val medico: String,
    val vitals: Vitals,
    val diagnosticos: List<DiagnosticoCie10>,
    val subjective: String,
    val objective: String,
    val assessment: String,
    val plan: String,
    /** Free-text indications: anything not prescribed from the formulary through [prescripciones]. */
    val rx: String,
    val pronostico: Pronostico,
    // Named `resultado` rather than the prototype's own field name `evolucion` --
    // `evolucion.evolucion` would be confusing next to the `Evolucion` class itself.
    val resultado: EvolucionResultado,
    val examenes: List<Examen>,
    val examenesObs: String,
    val status: NoteStatus = NoteStatus.SIGNED,
    val prescripciones: List<Prescripcion> = emptyList(),
)

data class Vitals(
    val pa: String,
    val fc: String,
    val fr: String,
    val temp: String,
    val satO2: String,
    val fio2: String,
)

/** The vital signs of a note, in the order of its form, with the units that the server's templates name too. */
enum class VitalSign(val label: String, val unit: String, private val valueIn: (Vitals) -> String) {
    PA("PA", "mmHg", Vitals::pa),
    FC("FC", "lpm", Vitals::fc),
    FR("FR", "rpm", Vitals::fr),
    TEMP("T°", "°C", Vitals::temp),
    SAT_O2("SatO2", "%", Vitals::satO2),
    FIO2("FiO2", "%", Vitals::fio2),
    ;

    /** For the field it is typed in, such as "PA (mmHg)". */
    val fieldLabel: String get() = "$label ($unit)"

    /** What [vitals] has for it, such as "118/76 mmHg", or null if it wasn't taken. A unit typed with the value isn't repeated. */
    fun shownIn(vitals: Vitals): String? {
        val value = valueIn(vitals).trim()
        return when {
            value.isEmpty() || value == "—" || value == "-" -> null
            value.endsWith(unit, ignoreCase = true) -> value
            unit == "%" -> "$value$unit"
            else -> "$value $unit"
        }
    }
}

data class DiagnosticoCie10(
    val codigoCie10: String,
    val descripcion: String,
)

data class Examen(
    val tipo: String,
    val nombre: String,
    val resultado: String,
    val unidad: String,
    val referencia: String,
    val fecha: String,
)

enum class Pronostico { RESERVADO, FAVORABLE, MALO }
enum class EvolucionResultado { ESTACIONARIA, FAVORABLE, DESFAVORABLE }

fun Pronostico.toDisplayLabel(): String = when (this) {
    Pronostico.RESERVADO -> "Reservado"
    Pronostico.FAVORABLE -> "Favorable"
    Pronostico.MALO -> "Malo"
}

fun EvolucionResultado.toDisplayLabel(): String = when (this) {
    EvolucionResultado.ESTACIONARIA -> "Estacionaria"
    EvolucionResultado.FAVORABLE -> "Favorable"
    EvolucionResultado.DESFAVORABLE -> "Desfavorable"
}
