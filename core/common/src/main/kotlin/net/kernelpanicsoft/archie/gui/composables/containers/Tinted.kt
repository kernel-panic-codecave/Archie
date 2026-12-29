package net.kernelpanicsoft.archie.gui.composables.containers

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.mojang.blaze3d.systems.RenderSystem
import net.kernelpanicsoft.archie.gui.layout.Layout
import net.kernelpanicsoft.archie.gui.layout.MeasurePolicy
import net.kernelpanicsoft.archie.gui.layout.MeasureResult
import net.kernelpanicsoft.archie.gui.layout.Renderer
import net.kernelpanicsoft.archie.gui.modifiers.Modifier
import net.kernelpanicsoft.archie.gui.nodes.UINode
import net.minecraft.client.gui.GuiGraphics

/**
 * The tints of the [Tinted]s being drawn, as ARGB, innermost last. The first is white and always there.
 *
 * A stack, because the shader colour is global: after a nested [Tinted], the outer one's tint has to be put back.
 */
private val tintStack = ArrayDeque<Int>().apply { addLast(-1) }

/** The red, green, blue and alpha of a colour, from 0 to 1. */
private fun Int.toRgbaFloats(): FloatArray = floatArrayOf(
	((this ushr 16) and 0xFF) / 255f,
	((this ushr 8) and 0xFF) / 255f,
	(this and 0xFF) / 255f,
	((this ushr 24) and 0xFF) / 255f,
)

/** Multiplies two ARGB colours. Used to combine nested tints. */
private fun multiplyArgb(a: Int, b: Int): Int {
	val af = a.toRgbaFloats()
	val bf = b.toRgbaFloats()
	fun mul(i: Int) = ((af[i] * bf[i]) * 255f).toInt().coerceIn(0, 255)
	return (mul(3) shl 24) or (mul(0) shl 16) or (mul(1) shl 8) or mul(2)
}

/**
 * Tints everything in [content], including text and textures. Nested tints are multiplied.
 *
 * @param tint the colour to multiply with, as ARGB. White changes nothing, and the alpha fades the content. Called every
 *   frame, so it can depend on the time.
 */
@Composable
fun Tinted(tint: () -> Int, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
	// Passes its constraints on and takes its child's size, so that it doesn't affect the layout.
	val measurePolicy = remember {
		MeasurePolicy { _, measurables, constraints ->
			val placeables = measurables.map { it.measure(constraints) }
			val width = maxOf(placeables.maxOfOrNull { it.width } ?: 0, constraints.minWidth)
			val height = maxOf(placeables.maxOfOrNull { it.height } ?: 0, constraints.minHeight)
			MeasureResult(width, height) { placeables.forEach { it.placeAt(0, 0) } }
		}
	}
	Layout(
		name = "Tinted",
		measurePolicy = measurePolicy,
		renderer = object : Renderer {
			override fun render(node: UINode, x: Int, y: Int, guiGraphics: GuiGraphics, mouseX: Int, mouseY: Int, partialTick: Float) {
				val combined = multiplyArgb(tintStack.last(), tint())
				tintStack.addLast(combined)
				if (combined != tintStack[tintStack.size - 2]) {
					guiGraphics.flush()
					val rgba = combined.toRgbaFloats()
					RenderSystem.setShaderColor(rgba[0], rgba[1], rgba[2], rgba[3])
				}
			}

			override fun renderAfterChildren(node: UINode, x: Int, y: Int, guiGraphics: GuiGraphics, mouseX: Int, mouseY: Int, partialTick: Float) {
				val popped = tintStack.removeLast()
				val restored = tintStack.last()
				if (popped != restored) {
					guiGraphics.flush()
					val rgba = restored.toRgbaFloats()
					RenderSystem.setShaderColor(rgba[0], rgba[1], rgba[2], rgba[3])
				}
			}
		},
		modifier = modifier,
		content = content,
	)
}
