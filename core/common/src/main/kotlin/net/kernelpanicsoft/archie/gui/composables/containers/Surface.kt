package net.kernelpanicsoft.archie.gui.composables.containers

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import net.kernelpanicsoft.archie.gui.composables.theme.TextureStates
import net.kernelpanicsoft.archie.gui.layout.Alignment
import net.kernelpanicsoft.archie.gui.layout.BoxMeasurePolicy
import net.kernelpanicsoft.archie.gui.layout.Layout
import net.kernelpanicsoft.archie.gui.layout.Renderer
import net.kernelpanicsoft.archie.gui.modifiers.Modifier
import net.kernelpanicsoft.archie.gui.modifiers.debug
import net.kernelpanicsoft.archie.gui.nodes.UINode
import net.kernelpanicsoft.archie.gui.theme.LocalTheme
import net.kernelpanicsoft.archie.gui.theme.ThemeVariants
import net.kernelpanicsoft.archie.gui.theme.intrinsicSizeModifier
import net.kernelpanicsoft.archie.gui.util.extension.drawThemeState
import net.kernelpanicsoft.archie.gui.util.extension.invoke
import net.minecraft.client.gui.GuiGraphics


/**
 * A [Box][net.kernelpanicsoft.archie.gui.layout.Box] with a theme texture as its background. [Panel] is one with padding.
 *
 * A nine-slice texture fits any size. Any other is stretched, and the surface is at least as large as the texture.
 *
 * @param contentAlignment where the content is placed
 * @param texture the theme texture
 * @param variant the variant of the texture, see [ThemeVariants]
 * @param stateName the state of the texture, one of [TextureStates]. For surfaces with several looks, such as
 *   [NodeFrame].
 * @param propagateMinConstraints whether the content has to be at least as large as the surface's minimum size
 * @param drawOverContent whether the texture is drawn on top of the content, for a frame with a transparent middle
 */
@Composable
fun Surface(
	contentAlignment: Alignment = Alignment.TopStart,
	modifier: Modifier = Modifier,
	texture: String = "surface",
	variant: String = ThemeVariants.DEFAULT,
	stateName: String = TextureStates.DEFAULT,
	drawOverContent: Boolean = false,
	propagateMinConstraints: Boolean = false,
	content: @Composable () -> Unit
) {
	val measurePolicy = remember(contentAlignment, propagateMinConstraints) {
		BoxMeasurePolicy(contentAlignment, propagateMinConstraints)
	}
	val theme = LocalTheme.current
	val composableTheme = theme.getComposableTheme(texture)
	val state = composableTheme.getState(stateName, variant)

	Layout(
		name = "Surface",
		measurePolicy = measurePolicy,
		renderer = object : Renderer
		{
			override fun render(
				node: UINode,
				x: Int,
				y: Int,
				guiGraphics: GuiGraphics,
				mouseX: Int,
				mouseY: Int,
				partialTick: Float
			) {
				if (!drawOverContent) guiGraphics { drawThemeState(state, x, y, node.width, node.height) }
			}

			override fun renderAfterChildren(
				node: UINode,
				x: Int,
				y: Int,
				guiGraphics: GuiGraphics,
				mouseX: Int,
				mouseY: Int,
				partialTick: Float
			) {
				if (drawOverContent) guiGraphics { drawThemeState(state, x, y, node.width, node.height) }
			}
		},
		modifier = Modifier.debug(state.texture.toString()).then(composableTheme.intrinsicSizeModifier()) then modifier,
		content = content
	)
}