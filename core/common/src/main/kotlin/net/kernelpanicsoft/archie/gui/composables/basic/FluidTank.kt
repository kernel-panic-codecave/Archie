package net.kernelpanicsoft.archie.gui.composables.basic

import androidx.compose.runtime.Composable
import dev.architectury.fluid.FluidStack
import net.kernelpanicsoft.archie.gui.composables.theme.TextureStates
import net.kernelpanicsoft.archie.gui.layout.Layout
import net.kernelpanicsoft.archie.gui.layout.MeasureResult
import net.kernelpanicsoft.archie.gui.layout.Renderer
import dev.architectury.hooks.fluid.FluidStackHooks
import net.kernelpanicsoft.archie.gui.modifiers.Modifier
import net.kernelpanicsoft.archie.gui.modifiers.sizeIn
import net.kernelpanicsoft.archie.gui.nodes.UINode
import net.kernelpanicsoft.archie.gui.theme.LocalTheme
import net.kernelpanicsoft.archie.gui.theme.ThemeVariants
import net.kernelpanicsoft.archie.gui.util.extension.drawThemeState
import net.kernelpanicsoft.archie.gui.util.extension.invoke
import net.kernelpanicsoft.archie.gui.util.extension.scissor
import net.minecraft.client.gui.GuiGraphics

private const val FLUID_TANK_MIN_WIDTH = 18
private const val FLUID_TANK_MIN_HEIGHT = 54
private const val FLUID_TANK_INSET = 1

/**
 * A tank showing a fluid and how full it is. Uses the theme's `fluid_tank` texture.
 *
 * @param fluid the fluid and its amount
 * @param capacity the most it can hold. The tank is empty if this is 0.
 * @param variant the theme variant
 */
@Composable
fun FluidTank(
	fluid: FluidStack,
	capacity: Long,
	modifier: Modifier = Modifier,
	variant: String = ThemeVariants.DEFAULT,
)
{
	val theme = LocalTheme.current.getComposableTheme("fluid_tank")
	val sizeModifier = Modifier.sizeIn(minWidth = FLUID_TANK_MIN_WIDTH, minHeight = FLUID_TANK_MIN_HEIGHT)

	Layout(
		name = "FluidTank",
		measurePolicy = { _, _, constraints -> MeasureResult(constraints.minWidth, constraints.minHeight) {} },
		modifier = sizeModifier.then(modifier),
		renderer = object : Renderer
		{
			override fun render(
				node: UINode, x: Int, y: Int,
				guiGraphics: GuiGraphics, mouseX: Int, mouseY: Int, partialTick: Float,
			) = guiGraphics {
				val state = theme.getState(TextureStates.DEFAULT, variant)
				drawThemeState(state, x, y, node.width, node.height)

				if (fluid.isEmpty || capacity <= 0L) return@guiGraphics

				val fraction = (fluid.amount.toDouble() / capacity.toDouble()).coerceIn(0.0, 1.0).toFloat()
				val sprite = FluidStackHooks.getStillTexture(fluid.fluid) ?: return@guiGraphics

				val innerX = x + FLUID_TANK_INSET
				val innerY = y + FLUID_TANK_INSET
				val innerW = (node.width - FLUID_TANK_INSET * 2).coerceAtLeast(0)
				val innerH = (node.height - FLUID_TANK_INSET * 2).coerceAtLeast(0)
				val fillH = (innerH * fraction).toInt()
				val fillY = innerY + innerH - fillH

				if (innerW <= 0 || fillH <= 0) return@guiGraphics

				val tint = FluidStackHooks.getColor(fluid.fluid)
				val a = ((tint ushr 24) and 0xFF) / 255f
				val r = ((tint ushr 16) and 0xFF) / 255f
				val g = ((tint ushr 8) and 0xFF) / 255f
				val b = (tint and 0xFF) / 255f

				// Tiled, because a 16px texture stretched over a tall tank no longer looks like a fluid.
				val tileWidth = sprite.contents().width()
				val tileHeight = sprite.contents().height()
				if (tileWidth <= 0 || tileHeight <= 0) return@guiGraphics

				val bottom = innerY + innerH
				scissor(innerX, fillY, innerX + innerW, bottom) {
					// Starts at the bottom so that the pattern doesn't move with the level. The scissor cuts off what
					// sticks out at the top and right.
					// Vanilla's blit order is (x, y, blitOffset, width, height, sprite, ...).
					var tileY = bottom - tileHeight
					while (tileY + tileHeight > fillY) {
						var tileX = innerX
						while (tileX < innerX + innerW) {
							blit(tileX, tileY, 0, tileWidth, tileHeight, sprite, r, g, b, a)
							tileX += tileWidth
						}
						tileY -= tileHeight
					}
				}
			}
		},
	)
}
