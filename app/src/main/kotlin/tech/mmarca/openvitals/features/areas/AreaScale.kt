package tech.mmarca.openvitals.features.areas

import tech.mmarca.openvitals.domain.daily.NormScale
import tech.mmarca.openvitals.domain.daily.RatingLevel

/** The level of each of the five bands, in ascending value order. */
fun NormScale.bandLevels(): List<RatingLevel> = foldedLevels
    ?: List(5) { band -> if (higherIsBetter) RatingLevel.entries[band] else RatingLevel.entries[4 - band] }

/**
 * Where [value] sits on a bar of five equal bands, from 0 to 1. The open end
 * bands are as wide as their neighbour, and a value past them stops at the edge.
 */
fun NormScale.positionOf(value: Double): Float {
    val band = cuts.count { value >= it }
    val low = if (band == 0) cuts[0] - (cuts[1] - cuts[0]) else cuts[band - 1]
    val high = if (band == 4) cuts[3] + (cuts[3] - cuts[2]) else cuts[band]
    val within = ((value - low) / (high - low)).coerceIn(0.0, 1.0)
    return ((band + within) / 5.0).toFloat()
}
