package net.kernelpanicsoft.archie.gui.util

import kotlinx.serialization.Serializable
import net.minecraft.ChatFormatting
import net.minecraft.network.chat.TextColor
import net.minecraft.util.Mth
import net.minecraft.world.item.DyeColor
import kotlin.random.Random

/**
 * A colour. It can be serialized.
 * ```kotlin
 * val red = KColor.RED
 * val orange = KColor.ofRgb(0xFF8C00)
 * val translucent = KColor.ofArgb(0x80FF0000L)
 * val green = KColor.ofHsv(0.33f, 1f, 0.8f)
 * ```
 *
 * @property red from 0 to 255
 * @property green from 0 to 255
 * @property blue from 0 to 255
 * @property alpha from 0, transparent, to 255, opaque
 */
@Serializable
data class KColor(
    val red: Int = 0,
    val green: Int = 0,
    val blue: Int = 0,
    val alpha: Int = 255,
) {
    companion object {
        // ── Predefined colours ──────────────────────────────────
        val WHITE      = ofRgb(0xFFFFFF)
        val LIGHT_GRAY = ofRgb(0xC0C0C0)
        val GRAY       = ofRgb(0x808080)
        val DARK_GRAY  = ofRgb(0x404040)
        val BLACK      = ofRgb(0x000000)
        val RED        = ofRgb(0xFF0000)
        val PINK       = ofRgb(0xFFAFAF)
        val ORANGE     = ofRgb(0xFFA500)
        val YELLOW     = ofRgb(0xFFFF00)
        val GREEN      = ofRgb(0x4CAF50)
        val MAGENTA    = ofRgb(0xFF00FF)
        val CYAN       = ofRgb(0x00FFFF)
        val LIGHT_BLUE = ofRgb(0x2196F3)
        val BLUE       = ofRgb(0x0000FF)

        /** A colour from a number like `0xAARRGGBB`. */
        fun ofArgb(argb: Long): KColor = KColor(
            red   = (argb shr 16 and 255).toInt(),
            green = (argb shr 8  and 255).toInt(),
            blue  = (argb        and 255).toInt(),
            alpha = (argb shr 24).toInt(),
        )

        /** An opaque colour from a number like `0xRRGGBB`. */
        fun ofRgb(rgb: Int): KColor = KColor(
            red   = rgb shr 16 and 255,
            green = rgb shr 8  and 255,
            blue  = rgb        and 255,
        )

        /** An opaque colour from its hue, saturation and brightness, each from 0 to 1. */
        fun ofHsv(hue: Float, saturation: Float, value: Float): KColor =
            ofRgb(Mth.hsvToRgb(hue - 0.5e-7f, saturation, value))

        /** A colour from its hue, saturation, brightness and opacity, each from 0 to 1. */
        fun ofHsv(hue: Float, saturation: Float, value: Float, alpha: Float): KColor =
            ofArgb(((alpha * 255).toInt().toLong() shl 24 or Mth.hsvToRgb(hue - 0.5e-7f, saturation, value).toLong()))

        /** The colour of a [ChatFormatting], or black if it has none. */
        fun ofFormatting(formatting: ChatFormatting): KColor = ofRgb(formatting.color ?: 0)

        /** The colour of a dye. */
        fun ofDye(dye: DyeColor): KColor = ofArgb(dye.textureDiffuseColor.toLong())

        /**
         * A random colour.
         *
         * @param alpha whether the opacity is random too
         */
        fun random(alpha: Boolean = true): KColor =
            if (alpha) ofArgb(Random.nextLong(0x100000000) or 0xFF000000L)
            else ofRgb(Random.nextInt(0x1000000))
    }

    /**
     * The packed RGB integer representation (no alpha channel, in the form `0xRRGGBB`).
     */
    val rgb: Int get() = (red shl 16) or (green shl 8) or blue

    /**
     * The packed ARGB integer representation (in the form `0xAARRGGBB`).
     */
    val argb: Int get() = (alpha shl 24) or (red shl 16) or (green shl 8) or blue

    /** This colour for use in text, without its opacity. */
    fun toTextColor(): TextColor = TextColor.fromRgb(rgb)
}
