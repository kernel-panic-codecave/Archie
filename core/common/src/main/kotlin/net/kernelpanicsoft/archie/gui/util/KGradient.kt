package net.kernelpanicsoft.archie.gui.util

import kotlinx.serialization.Serializable

/**
 * A colour gradient: [KColor] stops at positions along 0..1, sampled linearly between them (each channel, alpha too).
 * Stops are kept sorted by position; a gradient has at least one.
 *
 * @property stops The stops, sorted by [Stop.position].
 */
@Serializable
data class KGradient(val stops: List<Stop>) {
    /**
     * One stop of a [KGradient].
     *
     * @property position Where along the gradient it sits (0..1).
     * @property color    Its colour.
     */
    @Serializable
    data class Stop(val position: Float, val color: KColor)

    init {
        require(stops.isNotEmpty()) { "A gradient needs at least one stop" }
    }

    /** The colour at [t] (clamped to 0..1): linear between the stops either side, the end stops' beyond them. */
    fun sample(t: Float): KColor {
        val sorted = sorted().stops
        val x = t.coerceIn(0f, 1f)
        if (x <= sorted.first().position) return sorted.first().color
        if (x >= sorted.last().position) return sorted.last().color
        val upper = sorted.indexOfFirst { it.position >= x }
        val a = sorted[upper - 1]
        val b = sorted[upper]
        val f = if (b.position > a.position) (x - a.position) / (b.position - a.position) else 0f
        fun mix(p: Int, q: Int) = Math.round(p + (q - p) * f)
        return KColor(mix(a.color.red, b.color.red), mix(a.color.green, b.color.green), mix(a.color.blue, b.color.blue), mix(a.color.alpha, b.color.alpha))
    }

    /** This gradient with its stops sorted by position. */
    fun sorted(): KGradient = if (stops.zipWithNext().all { (a, b) -> a.position <= b.position }) this else KGradient(stops.sortedBy { it.position })

    companion object {
        /** A gradient of [colors] spaced evenly from 0 to 1. */
        fun even(vararg colors: KColor): KGradient = KGradient(colors.mapIndexed { i, c -> Stop(if (colors.size == 1) 0f else i / (colors.size - 1f), c) })
    }
}
