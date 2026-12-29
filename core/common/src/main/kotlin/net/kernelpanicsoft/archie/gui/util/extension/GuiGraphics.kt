package net.kernelpanicsoft.archie.gui.util.extension

import com.mojang.blaze3d.platform.GlStateManager.DestFactor
import com.mojang.blaze3d.platform.GlStateManager.SourceFactor
import com.mojang.blaze3d.systems.RenderSystem
import com.mojang.blaze3d.vertex.BufferUploader
import com.mojang.blaze3d.vertex.DefaultVertexFormat
import com.mojang.blaze3d.vertex.PoseStack
import com.mojang.blaze3d.vertex.Tesselator
import com.mojang.blaze3d.vertex.VertexFormat
import net.kernelpanicsoft.archie.gui.layout.IntRect
import net.kernelpanicsoft.archie.gui.theme.SimpleThemeState
import net.kernelpanicsoft.archie.gui.theme.ThemeState
import net.kernelpanicsoft.archie.util.requireMinecraftClient
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.renderer.GameRenderer
import net.minecraft.client.renderer.RenderType
import net.minecraft.client.renderer.texture.TextureAtlasSprite
import net.minecraft.client.resources.metadata.gui.GuiSpriteScaling
import net.minecraft.resources.ResourceLocation
import kotlin.math.cos
import kotlin.math.sin

private fun ResourceLocation.isAtlasSprite(): Boolean =
    !path.startsWith("textures/") && !path.endsWith(".png")

/**
 * Draws a theme texture, with the tint of a [Tinted][net.kernelpanicsoft.archie.gui.composables.containers.Tinted] around
 * it.
 *
 * Minecraft's own method ignores [RenderSystem.setShaderColor] for sprites, as its shader has no colour. With a tint, the
 * functions below are used. They are copies of Minecraft's private ones with a colour added.
 */
fun GuiGraphics.drawThemeState(state: ThemeState, x: Int, y: Int, width: Int, height: Int) {
    state as SimpleThemeState
    val color = RenderSystem.getShaderColor()
    val tinted = color[0] != 1f || color[1] != 1f || color[2] != 1f || color[3] != 1f
    if (tinted && state.texture.isAtlasSprite()) {
        val sprite = requireMinecraftClient.guiSprites.getSprite(state.texture)
        when (val scaling = requireMinecraftClient.guiSprites.getSpriteScaling(sprite)) {
            is GuiSpriteScaling.NineSlice -> blitNineSlicedSpriteTinted(sprite, scaling, x, y, width, height, color[0], color[1], color[2], color[3])
            is GuiSpriteScaling.Tile -> blitTiledSpriteTinted(sprite, x, y, width, height, 0, 0, scaling.width(), scaling.height(), scaling.width(), scaling.height(), color[0], color[1], color[2], color[3])
            else -> blitSpriteTinted(sprite, x, y, width, height, color[0], color[1], color[2], color[3])
        }
    } else if (tinted) {
        blitTinted(state, x, y, color[0], color[1], color[2], color[3])
    } else if (state.texture.isAtlasSprite()) {
        blitSprite(state.texture, x, y, width, height)
    } else {
        blit(state, x, y)
    }
}

/** `GuiGraphics.innerBlit` with a colour, which is private in Minecraft. */
private fun GuiGraphics.innerBlitTinted(
    atlasLocation: ResourceLocation,
    x1: Int, x2: Int, y1: Int, y2: Int,
    minU: Float, maxU: Float, minV: Float, maxV: Float,
    red: Float, green: Float, blue: Float, alpha: Float,
    z: Float = 0f,
) {
    RenderSystem.setShaderTexture(0, atlasLocation)
    RenderSystem.setShader(GameRenderer::getPositionTexColorShader)
    RenderSystem.enableBlend()
    val matrix = pose().last().pose()
    val buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR)
    buffer.addVertex(matrix, x1.toFloat(), y1.toFloat(), z).setUv(minU, minV).setColor(red, green, blue, alpha)
    buffer.addVertex(matrix, x1.toFloat(), y2.toFloat(), z).setUv(minU, maxV).setColor(red, green, blue, alpha)
    buffer.addVertex(matrix, x2.toFloat(), y2.toFloat(), z).setUv(maxU, maxV).setColor(red, green, blue, alpha)
    buffer.addVertex(matrix, x2.toFloat(), y1.toFloat(), z).setUv(maxU, minV).setColor(red, green, blue, alpha)
    BufferUploader.drawWithShader(buffer.buildOrThrow())
    RenderSystem.disableBlend()
}

/** `GuiGraphics.blitSprite` with a colour: draws a part of a sprite. */
private fun GuiGraphics.blitSpriteTinted(
    sprite: TextureAtlasSprite, textureWidth: Int, textureHeight: Int, uPosition: Int, vPosition: Int,
    x: Int, y: Int, uWidth: Int, vHeight: Int,
    red: Float, green: Float, blue: Float, alpha: Float,
) {
    if (uWidth != 0 && vHeight != 0) {
        innerBlitTinted(
            sprite.atlasLocation(), x, x + uWidth, y, y + vHeight,
            sprite.getU(uPosition.toFloat() / textureWidth), sprite.getU((uPosition + uWidth).toFloat() / textureWidth),
            sprite.getV(vPosition.toFloat() / textureHeight), sprite.getV((vPosition + vHeight).toFloat() / textureHeight),
            red, green, blue, alpha,
        )
    }
}

/** `GuiGraphics.blitSprite` with a colour: draws a whole sprite, stretched to fit. */
private fun GuiGraphics.blitSpriteTinted(sprite: TextureAtlasSprite, x: Int, y: Int, width: Int, height: Int, red: Float, green: Float, blue: Float, alpha: Float) {
    if (width != 0 && height != 0) {
        innerBlitTinted(sprite.atlasLocation(), x, x + width, y, y + height, sprite.getU0(), sprite.getU1(), sprite.getV0(), sprite.getV1(), red, green, blue, alpha)
    }
}

/** `GuiGraphics.blitTiledSprite` with a colour: fills an area by repeating a part of a sprite. */
private fun GuiGraphics.blitTiledSpriteTinted(
    sprite: TextureAtlasSprite, x: Int, y: Int, width: Int, height: Int, uPosition: Int, vPosition: Int,
    spriteWidth: Int, spriteHeight: Int, nineSliceWidth: Int, nineSliceHeight: Int,
    red: Float, green: Float, blue: Float, alpha: Float,
) {
    if (width <= 0 || height <= 0) return
    require(spriteWidth > 0 && spriteHeight > 0) { "Tiled sprite texture size must be positive, got ${spriteWidth}x${spriteHeight}" }
    var i = 0
    while (i < width) {
        val j = minOf(spriteWidth, width - i)
        var k = 0
        while (k < height) {
            val l = minOf(spriteHeight, height - k)
            blitSpriteTinted(sprite, nineSliceWidth, nineSliceHeight, uPosition, vPosition, x + i, y + k, j, l, red, green, blue, alpha)
            k += spriteHeight
        }
        i += spriteWidth
    }
}

/**
 * `GuiGraphics.blitNineSlicedSprite` with a colour: keeps the corners as they are, and repeats the edges and the middle.
 */
private fun GuiGraphics.blitNineSlicedSpriteTinted(
    sprite: TextureAtlasSprite, nineSlice: GuiSpriteScaling.NineSlice, x: Int, y: Int, width: Int, height: Int,
    red: Float, green: Float, blue: Float, alpha: Float,
) {
    val border = nineSlice.border()
    val i = minOf(border.left(), width / 2)
    val j = minOf(border.right(), width / 2)
    val k = minOf(border.top(), height / 2)
    val l = minOf(border.bottom(), height / 2)
    val nw = nineSlice.width()
    val nh = nineSlice.height()
    when {
        width == nw && height == nh -> {
            blitSpriteTinted(sprite, nw, nh, 0, 0, x, y, width, height, red, green, blue, alpha)
        }
        height == nh -> {
            blitSpriteTinted(sprite, nw, nh, 0, 0, x, y, i, height, red, green, blue, alpha)
            blitTiledSpriteTinted(sprite, x + i, y, width - j - i, height, i, 0, nw - j - i, nh, nw, nh, red, green, blue, alpha)
            blitSpriteTinted(sprite, nw, nh, nw - j, 0, x + width - j, y, j, height, red, green, blue, alpha)
        }
        width == nw -> {
            blitSpriteTinted(sprite, nw, nh, 0, 0, x, y, width, k, red, green, blue, alpha)
            blitTiledSpriteTinted(sprite, x, y + k, width, height - l - k, 0, k, nw, nh - l - k, nw, nh, red, green, blue, alpha)
            blitSpriteTinted(sprite, nw, nh, 0, nh - l, x, y + height - l, width, l, red, green, blue, alpha)
        }
        else -> {
            blitSpriteTinted(sprite, nw, nh, 0, 0, x, y, i, k, red, green, blue, alpha)
            blitTiledSpriteTinted(sprite, x + i, y, width - j - i, k, i, 0, nw - j - i, k, nw, nh, red, green, blue, alpha)
            blitSpriteTinted(sprite, nw, nh, nw - j, 0, x + width - j, y, j, k, red, green, blue, alpha)
            blitSpriteTinted(sprite, nw, nh, 0, nh - l, x, y + height - l, i, l, red, green, blue, alpha)
            blitTiledSpriteTinted(sprite, x + i, y + height - l, width - j - i, l, i, nh - l, nw - j - i, l, nw, nh, red, green, blue, alpha)
            blitSpriteTinted(sprite, nw, nh, nw - j, nh - l, x + width - j, y + height - l, j, l, red, green, blue, alpha)
            blitTiledSpriteTinted(sprite, x, y + k, i, height - l - k, 0, k, i, nh - l - k, nw, nh, red, green, blue, alpha)
            blitTiledSpriteTinted(sprite, x + i, y + k, width - j - i, height - l - k, i, k, nw - j - i, nh - l - k, nw, nh, red, green, blue, alpha)
            blitTiledSpriteTinted(sprite, x + width - j, y + k, i, height - l - k, nw - j, k, j, nh - l - k, nw, nh, red, green, blue, alpha)
        }
    }
}

/** A helper extension to blit a SimpleThemeState without manually extracting all its properties. */
fun GuiGraphics.blit(state: SimpleThemeState, x: Int, y: Int) {
    this.blit(
        state.texture,
        x,
        y,
        state.width,
        state.height,
        state.u.toFloat(),
        state.v.toFloat(),
        state.uWidth,
        state.vHeight,
        state.textureSize.width,
        state.textureSize.height,
    )
}

/** Draws a texture that isn't a sprite with a colour. */
private fun GuiGraphics.blitTinted(state: SimpleThemeState, x: Int, y: Int, red: Float, green: Float, blue: Float, alpha: Float) {
    innerBlitTinted(
        state.texture,
        x, x + state.width, y, y + state.height,
        state.u.toFloat() / state.textureSize.width, (state.u + state.uWidth).toFloat() / state.textureSize.width,
        state.v.toFloat() / state.textureSize.height, (state.v + state.vHeight).toFloat() / state.textureSize.height,
        red, green, blue, alpha,
    )
}

/** How something drawn is combined with what's already there. */
enum class BlitBlend {
	/** Covers it, as far as it's opaque. */
	ALPHA,

	/** Adds to it, making it brighter. For light, such as stars. */
	ADDITIVE,
}

/**
 * Fills an area by repeating a texture, which can be turned and blended.
 *
 * @param degrees how far the texture is turned clockwise, about the middle of the area. The area itself isn't turned.
 */
fun GuiGraphics.blitTiled(
	atlasLocation: ResourceLocation, x: Int, y: Int, uOffset: Float, vOffset: Float,
	width: Int, height: Int, textureWidth: Int, textureHeight: Int,
	red: Float, green: Float, blue: Float, alpha: Float,
	degrees: Float = 0f,
	blend: BlitBlend = BlitBlend.ALPHA,
) {
	val minU = uOffset / textureWidth
	val maxU = (uOffset + width) / textureWidth
	val minV = vOffset / textureHeight
	val maxV = (vOffset + height) / textureHeight
	val centerU = (minU + maxU) / 2f
	val centerV = (minV + maxV) / 2f
	val radians = Math.toRadians(degrees.toDouble())
	val cos = cos(radians).toFloat()
	val sin = sin(radians).toFloat()

	// Turned about the middle of the area. Corners that leave the texture wrap around.
	fun turn(u: Float, v: Float): FloatArray {
		val du = u - centerU
		val dv = v - centerV
		return floatArrayOf(centerU + du * cos - dv * sin, centerV + du * sin + dv * cos)
	}

	val topLeft = turn(minU, minV)
	val bottomLeft = turn(minU, maxV)
	val bottomRight = turn(maxU, maxV)
	val topRight = turn(maxU, minV)

	RenderSystem.setShaderTexture(0, atlasLocation)
	RenderSystem.setShader(GameRenderer::getPositionTexColorShader)
	RenderSystem.enableBlend()
	if (blend == BlitBlend.ADDITIVE) RenderSystem.blendFunc(SourceFactor.SRC_ALPHA, DestFactor.ONE)
	val matrix = pose().last().pose()
	val buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR)
	buffer.addVertex(matrix, x.toFloat(), y.toFloat(), 0f).setUv(topLeft[0], topLeft[1]).setColor(red, green, blue, alpha)
	buffer.addVertex(matrix, x.toFloat(), (y + height).toFloat(), 0f).setUv(bottomLeft[0], bottomLeft[1]).setColor(red, green, blue, alpha)
	buffer.addVertex(matrix, (x + width).toFloat(), (y + height).toFloat(), 0f).setUv(bottomRight[0], bottomRight[1]).setColor(red, green, blue, alpha)
	buffer.addVertex(matrix, (x + width).toFloat(), y.toFloat(), 0f).setUv(topRight[0], topRight[1]).setColor(red, green, blue, alpha)
	BufferUploader.drawWithShader(buffer.buildOrThrow())
	if (blend == BlitBlend.ADDITIVE) RenderSystem.defaultBlendFunc()
	RenderSystem.disableBlend()
}

/** Draws a part of a texture with a colour. */
fun GuiGraphics.blitTinted(
    atlasLocation: ResourceLocation, x: Int, y: Int, uOffset: Float, vOffset: Float,
    width: Int, height: Int, textureWidth: Int, textureHeight: Int,
    red: Float, green: Float, blue: Float, alpha: Float,
) {
    innerBlitTinted(
        atlasLocation,
        x, x + width, y, y + height,
        uOffset / textureWidth, (uOffset + width) / textureWidth,
        vOffset / textureHeight, (vOffset + height) / textureHeight,
        red, green, blue, alpha,
    )
}

/** Fills a rectangle with a 4-corner color gradient using the default GUI [RenderType]. */
fun GuiGraphics.fillGradient(
    x: Int,
    y: Int,
    width: Int,
    height: Int,
    topLeftColor: Int,
    topRightColor: Int,
    bottomLeftColor: Int,
    bottomRightColor: Int,
) = fillGradient(
    RenderType.gui(),
    x,
    y,
    width,
    height,
    topLeftColor,
    topRightColor,
    bottomLeftColor,
    bottomRightColor,
)

/** Fills an area with a gradient between a colour at each corner. */
fun GuiGraphics.fillGradient(
    type: RenderType,
    x: Int,
    y: Int,
    width: Int,
    height: Int,
    topLeftColor: Int,
    topRightColor: Int,
    bottomLeftColor: Int,
    bottomRightColor: Int,
) {
    val buffer = bufferSource().getBuffer(type)
    val matrix = pose().last().pose()

    buffer.addVertex(matrix, x + width, y, 0).setColor(topRightColor)
    buffer.addVertex(matrix, x, y, 0).setColor(topLeftColor)
    buffer.addVertex(matrix, x, y + height, 0).setColor(bottomLeftColor)
    buffer.addVertex(matrix, x + width, y + height, 0).setColor(bottomRightColor)
}

/** Draws an unfilled rectangle outline of [thickness] pixels using the default GUI [RenderType]. */
fun GuiGraphics.drawRectOutline(
    x: Int,
    y: Int,
    width: Int,
    height: Int,
    color: Int,
    thickness: Int = 1,
) = drawRectOutline(RenderType.gui(), x, y, width, height, color, thickness)

/** Draws an unfilled rectangle outline of [thickness] pixels as four filled edge strips. */
fun GuiGraphics.drawRectOutline(
    type: RenderType,
    x: Int,
    y: Int,
    width: Int,
    height: Int,
    color: Int,
    thickness: Int = 1,
) {
    fill(type, x, y, x + width, y + thickness, color)
    fill(type, x, y + height - thickness, x + width, y + height, color)

    fill(type, x, y + thickness, x + thickness, y + height - thickness, color)
    fill(type, x + width - thickness, y + thickness, x + width, y + height - thickness, color)
}

inline operator fun <T> PoseStack.invoke(block: PoseStack.() -> T): T
{
    pushPose()
    try
    {
        return block()
    }
    finally
    {
        popPose()
    }
}

/** Runs [block] with its own pose, so that moving or scaling in it doesn't affect anything drawn later. */
inline fun <T> GuiGraphics.pose(block: PoseStack.() -> T): T = pose().invoke(block)

/** Runs [block] with drawing limited to an area, in pixels on the screen. */
fun <T> GuiGraphics.scissor(minX: Int, minY: Int, maxX: Int, maxY: Int, block: () -> T): T
{
    enableScissor(minX, minY, maxX, maxY)
    try
    {
        return block()
    }
    finally
    {
        disableScissor()
    }
}

/** Overload of [scissor] taking the clip bounds as an [IntRect]. */
fun <T> GuiGraphics.scissor(rect: IntRect, block: () -> T): T
{
    val (minX: Int, minY: Int, maxX: Int, maxY: Int) = rect
    return scissor(minX, minY, maxX, maxY, block)
}

/** Runs [block] with this as the receiver, to draw several things without repeating `guiGraphics`. */
operator fun GuiGraphics.invoke(block: GuiGraphics.() -> Unit): Unit = block()
