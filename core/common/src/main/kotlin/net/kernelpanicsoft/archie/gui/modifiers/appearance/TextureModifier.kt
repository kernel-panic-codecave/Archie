package net.kernelpanicsoft.archie.gui.modifiers.appearance

import androidx.compose.runtime.Stable
import net.kernelpanicsoft.archie.gui.modifiers.Modifier
import net.minecraft.resources.ResourceLocation

/**
 * Replaces the texture of a [Slot][net.kernelpanicsoft.archie.gui.Slot] or other widget that supports it. A widget can
 * only have one.
 *
 * @property texture the texture to use
 */
data class TextureModifier(val texture: ResourceLocation) : Modifier.Element<TextureModifier> {
    override fun mergeWith(other: TextureModifier): TextureModifier =
        throw UnsupportedOperationException("TextureModifier cannot be merged; only one texture can be active at a time.")
}

/**
 * Replaces the texture of a widget that supports it, such as a [Slot][net.kernelpanicsoft.archie.gui.Slot]. Using this
 * twice on the same widget throws an exception.
 */
@Stable
fun Modifier.texture(texture: ResourceLocation): Modifier = this then TextureModifier(texture)
