package net.kernelpanicsoft.archie.gui.util

import androidx.compose.runtime.Immutable
import kotlinx.serialization.Serializable

/**
 * A colour as hue, saturation, brightness and opacity, each from 0 to 1. Used by
 * [ColorPicker][net.kernelpanicsoft.archie.gui.composables.input.ColorPicker], where a [KColor] would lose the hue of
 * greys.
 * ```kotlin
 * var color = HsvColor.from(KColor.CYAN)
 * color = color.copy(saturation = 0.5f)
 * val result = color.toKColor()
 * ```
 *
 * @property hue the hue. Both 0 and 1 are red.
 * @property saturation from grey to full colour
 * @property value from black to full brightness
 * @property alpha from transparent to opaque
 */
@Immutable
data class HsvColor(
    val hue: Float,
    val saturation: Float,
    val value: Float,
    val alpha: Float,
) {
    /**
     * Converts this HSV colour to an equivalent [KColor] (ARGB).
     */
    fun toKColor(): KColor = KColor.ofHsv(hue, saturation, value, alpha)

    companion object {
        /** Converts a [KColor]. */
        fun from(color: KColor): HsvColor {
            val hsb = java.awt.Color.RGBtoHSB(color.red, color.green, color.blue, null)
            return HsvColor(
                hue        = hsb[0],
                saturation = hsb[1],
                value      = hsb[2],
                alpha      = color.alpha / 255f,
            )
        }
    }
}
