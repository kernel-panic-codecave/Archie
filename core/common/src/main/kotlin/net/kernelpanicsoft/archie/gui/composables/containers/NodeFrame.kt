package net.kernelpanicsoft.archie.gui.composables.containers

import androidx.compose.runtime.Composable
import net.kernelpanicsoft.archie.gui.composables.input.Clickable
import net.kernelpanicsoft.archie.gui.composables.theme.TextureStates
import net.kernelpanicsoft.archie.gui.layout.Alignment
import net.kernelpanicsoft.archie.gui.layout.Box
import net.kernelpanicsoft.archie.gui.modifiers.Modifier
import net.kernelpanicsoft.archie.gui.modifiers.position.padding
import net.kernelpanicsoft.archie.gui.nodes.UINode
import net.kernelpanicsoft.archie.gui.theme.ThemeVariants

/** Another name for [ThemeVariants.DEFAULT], to go with "goal" and "challenge". */
private const val TASK_VARIANT = "task"

/**
 * A frame for a node in a [NodeTreeView], like those of Minecraft's advancements. Uses the theme's `node_frame`
 * texture.
 *
 * @param variant the kind of node, as a theme variant: `"task"`, `"goal"`, `"challenge"` or one of your own.
 *   `"task"` is the default variant.
 * @param obtained whether the node is complete, which picks the [TextureStates.OBTAINED] or
 *   [TextureStates.UNOBTAINED] texture
 * @param onClick called when it's clicked, or `null` if it can't be
 */
@Composable
fun NodeFrame(
	modifier: Modifier = Modifier,
	variant: String = ThemeVariants.DEFAULT,
	obtained: Boolean = false,
	contentAlignment: Alignment = Alignment.Center,
	contentPadding: Int = 8,
	onClick: ((UINode) -> Unit)? = null,
	content: @Composable () -> Unit,
) {
	val frame: @Composable (Modifier) -> Unit = { frameModifier ->
		Surface(
			modifier = frameModifier,
			texture = "node_frame",
			variant = if (variant == TASK_VARIANT) ThemeVariants.DEFAULT else variant,
			stateName = if (obtained) TextureStates.OBTAINED else TextureStates.UNOBTAINED,
			contentAlignment = contentAlignment,
		) {
			Box(modifier = Modifier.padding(contentPadding), contentAlignment = contentAlignment) {
				content()
			}
		}
	}
	if (onClick != null) {
		Clickable(onClick = onClick, modifier = modifier) { _, _, _ -> frame(Modifier) }
	} else {
		frame(modifier)
	}
}
