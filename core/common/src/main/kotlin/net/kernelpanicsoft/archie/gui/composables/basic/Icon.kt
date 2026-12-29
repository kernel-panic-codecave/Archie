package net.kernelpanicsoft.archie.gui.composables.basic

import androidx.compose.runtime.Composable
import net.kernelpanicsoft.archie.gui.modifiers.Modifier
import net.kernelpanicsoft.archie.gui.modifiers.size
import net.minecraft.resources.ResourceLocation

/**
 * A square [Texture].
 *
 * @param texture the texture file
 * @param size the width and height to draw it at, in pixels
 * @param uOffset the left edge of the part to draw
 * @param vOffset the top edge of the part to draw
 * @param u the width of the part to draw
 * @param v the height of the part to draw
 * @param textureWidth the width of the whole texture
 * @param textureHeight the height of the whole texture
 */
@Composable
fun Icon(
    texture: ResourceLocation,
    size: Int = 16,
    uOffset: Float = 0f,
    vOffset: Float = 0f,
    u: Int = size,
    v: Int = size,
    textureWidth: Int = 256,
    textureHeight: Int = 256,
    modifier: Modifier = Modifier,
) {
    Texture(
        loc = texture,
        uOffset = uOffset,
        vOffset = vOffset,
        u = u,
        v = v,
        textureWidth = textureWidth,
        textureHeight = textureHeight,
        modifier = Modifier.size(size, size).then(modifier),
    )
}

