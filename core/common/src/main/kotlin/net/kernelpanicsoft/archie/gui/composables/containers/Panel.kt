package net.kernelpanicsoft.archie.gui.composables.containers

import androidx.compose.runtime.Composable
import net.kernelpanicsoft.archie.gui.composables.theme.TextureStates
import net.kernelpanicsoft.archie.gui.layout.Alignment
import net.kernelpanicsoft.archie.gui.layout.Box
import net.kernelpanicsoft.archie.gui.modifiers.Modifier
import net.kernelpanicsoft.archie.gui.modifiers.position.padding
import net.kernelpanicsoft.archie.gui.modifiers.width
import net.kernelpanicsoft.archie.gui.theme.ThemeVariants

/**
 * A [Surface] with padding, for grouping content.
 *
 * @param contentAlignment where the content is placed
 * @param contentWidth the width of the content in pixels, without padding, or `null` to fit the content
 * @param texture the theme texture of the background
 * @param variant the variant of the texture, see [ThemeVariants]
 * @param contentPadding the space around the content, in pixels
 * @param propagateMinConstraints whether the content has to be at least as large as the panel's minimum size
 * @param drawOverContent whether the texture is drawn on top of the content, see [Surface]
 */
@Composable
fun Panel(
	modifier: Modifier = Modifier,
	contentAlignment: Alignment = Alignment.TopStart,
	contentWidth: Int? = null,
	texture: String = "surface",
	variant: String = ThemeVariants.DEFAULT,
	stateName: String = TextureStates.DEFAULT,
	contentPadding: Int = 8,
	drawOverContent: Boolean = false,
	propagateMinConstraints: Boolean = false,
	content: @Composable () -> Unit,
) {
    val resolvedModifier = if (contentWidth != null) modifier.width(contentWidth + contentPadding*2) else modifier
    Surface(
        modifier = resolvedModifier,
        texture = texture,
        variant = variant,
	    stateName = stateName,
        contentAlignment = contentAlignment,
        drawOverContent = drawOverContent,
        propagateMinConstraints = propagateMinConstraints,
    ) {
        Box(
            modifier = Modifier.padding(contentPadding),
            contentAlignment = contentAlignment,
            propagateMinConstraints = propagateMinConstraints,
        ) {
            content()
        }
    }
}

