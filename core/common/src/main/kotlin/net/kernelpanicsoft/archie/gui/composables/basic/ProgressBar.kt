package net.kernelpanicsoft.archie.gui.composables.basic

import androidx.compose.runtime.Composable
import net.kernelpanicsoft.archie.gui.composables.theme.TextureStates
import net.kernelpanicsoft.archie.gui.layout.Layout
import net.kernelpanicsoft.archie.gui.layout.MeasureResult
import net.kernelpanicsoft.archie.gui.layout.Renderer
import net.kernelpanicsoft.archie.gui.modifiers.Modifier
import net.kernelpanicsoft.archie.gui.modifiers.sizeIn
import net.kernelpanicsoft.archie.gui.nodes.UINode
import net.kernelpanicsoft.archie.gui.theme.LocalTheme
import net.kernelpanicsoft.archie.gui.theme.ThemeVariants
import net.kernelpanicsoft.archie.gui.util.extension.drawThemeState
import net.kernelpanicsoft.archie.gui.util.extension.invoke
import net.minecraft.client.gui.GuiGraphics

internal const val FILL_BAR_MIN_WIDTH = 90
internal const val FILL_BAR_MIN_HEIGHT = 16

/** Which edge of a [ProgressBar]/[net.kernelpanicsoft.archie.gui.composables.basic.EnergyBar] the fill grows from. */
enum class ProgressDirection
{
	LEFT_TO_RIGHT,
	RIGHT_TO_LEFT,
	TOP_TO_BOTTOM,
	BOTTOM_TO_TOP,
}

/** A bar with a theme texture, filled with a colour up to [progress]. Shared by [ProgressBar] and [EnergyBar]. */
@Composable
internal fun ThemedFillBar(
	themeName: String,
	progress: Float,
	modifier: Modifier,
	direction: ProgressDirection,
	fillColor: Int,
	variant: String,
)
{
	val clamped = progress.coerceIn(0f, 1f)
	val theme = LocalTheme.current.getComposableTheme(themeName)
	val sizeModifier = Modifier.sizeIn(minWidth = FILL_BAR_MIN_WIDTH, minHeight = FILL_BAR_MIN_HEIGHT)

	Layout(
		name = themeName,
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

				var fx = x
				var fy = y
				var fw = node.width
				var fh = node.height
				when (direction)
				{
					ProgressDirection.LEFT_TO_RIGHT -> fw = (node.width * clamped).toInt()
					ProgressDirection.RIGHT_TO_LEFT ->
					{
						fw = (node.width * clamped).toInt()
						fx = x + node.width - fw
					}

					ProgressDirection.TOP_TO_BOTTOM -> fh = (node.height * clamped).toInt()
					ProgressDirection.BOTTOM_TO_TOP ->
					{
						fh = (node.height * clamped).toInt()
						fy = y + node.height - fh
					}
				}
				if (fw > 0 && fh > 0) fill(fx, fy, fx + fw, fy + fh, fillColor)
			}
		},
	)
}

/**
 * A progress bar. Uses the theme's `progress_bar` texture. To show a machine's progress, get it with
 * [observeProperty][net.kernelpanicsoft.archie.gui.blockentity.observeProperty].
 *
 * @param progress how much is filled, from 0 to 1
 * @param direction the edge it fills from
 * @param fillColor the colour of the filled part, as ARGB
 * @param variant the theme variant
 */
@Composable
fun ProgressBar(
	progress: Float,
	modifier: Modifier = Modifier,
	direction: ProgressDirection = ProgressDirection.LEFT_TO_RIGHT,
	fillColor: Int = 0xFF6BA8FF.toInt(),
	variant: String = ThemeVariants.DEFAULT,
) = ThemedFillBar("progress_bar", progress, modifier, direction, fillColor, variant)
