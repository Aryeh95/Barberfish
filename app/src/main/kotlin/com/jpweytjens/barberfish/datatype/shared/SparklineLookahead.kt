package com.jpweytjens.barberfish.datatype.shared

import com.jpweytjens.barberfish.extension.LOOKAHEAD_OPTIONS
import com.jpweytjens.barberfish.extension.SparklineConfig

// Barberfish+: the rider's own tap-cycle stops for the HUD strip and the Profile field. Stops are
// whole numbers in the rider's distance unit, like SparklineConfig.lookahead, so the strip, the
// pill and the tap announcements read them exactly as they read the built-in 2, 5, 10, 20.

private const val MAX_CUSTOM_SCALES = 8
private const val MIN_LOOKAHEAD_UNITS = 1
private const val MAX_LOOKAHEAD_UNITS = 200
private val SCALE_SPLIT_REGEX = Regex("[,;\\s/]+")

/** The stops a tap cycles through: the rider's own, or the built-in options. */
internal fun SparklineConfig.lookaheadStops(): List<Int> = lookaheadScales.ifEmpty {
    LOOKAHEAD_OPTIONS
}

/**
 * Replaces the rider's stops. Empty returns to the built-in options. The lookahead moves to the
 * first stop when it is not one of the new stops.
 */
internal fun SparklineConfig.withCustomScales(scales: List<Int>): SparklineConfig {
    val stops = scales.ifEmpty { LOOKAHEAD_OPTIONS }
    return copy(
        lookaheadScales = scales,
        lookahead = if (lookahead in stops) lookahead else stops.first(),
    )
}

/**
 * Reads a rider-entered list such as `"1, 3, 5, 10"` or `"1 2 5 8 km"` into stops, in the order
 * entered. Entries that are not whole numbers from 1 to 200 are dropped, and so are repeats; at
 * most eight are kept.
 */
internal fun parseLookaheadScalesInput(raw: String): List<Int> =
    raw.trim()
        .split(SCALE_SPLIT_REGEX)
        .mapNotNull { token ->
            token.dropLastWhile { it.isLetter() }.toDoubleOrNull()?.takeIf { it % 1.0 == 0.0 }
        }
        .map { it.toInt() }
        .filter { it in MIN_LOOKAHEAD_UNITS..MAX_LOOKAHEAD_UNITS }
        .distinct()
        .take(MAX_CUSTOM_SCALES)

internal fun formatLookaheadScalesInput(scales: List<Int>): String = scales.joinToString(", ")
