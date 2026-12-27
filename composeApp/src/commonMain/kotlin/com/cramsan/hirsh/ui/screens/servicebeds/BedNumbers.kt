package com.cramsan.hirsh.ui.screens.servicebeds

internal const val MAX_BEDS_AT_ONCE = 100
private val RANGE = Regex("""(\d+)\s*-\s*(\d+)""")

/**
 * The beds meant by a comma-separated list whose items may be ranges: "01-03, 15" is 01, 02, 03 and
 * 15. Only digits on both sides make a range, so "A-12" is one bed.
 *
 * Null when a range runs backwards or there are more than [MAX_BEDS_AT_ONCE] beds. Reading "12-01"
 * literally instead would create a bed by that name, which nobody could remove.
 */
internal fun parseBedNumbers(text: String): List<String>? {
    val numbers = text.split(',').map { it.trim() }.filter { it.isNotEmpty() }.flatMap { item ->
        val (first, last) = RANGE.matchEntire(item)?.destructured ?: return@flatMap listOf(item)
        val from = first.toIntOrNull() ?: return null
        val to = last.toIntOrNull() ?: return null
        if (to < from || to - from >= MAX_BEDS_AT_ONCE) return null
        (from..to).map { it.toString().padStart(first.length, '0') }
    }.distinct()
    return numbers.takeIf { it.size <= MAX_BEDS_AT_ONCE }
}
