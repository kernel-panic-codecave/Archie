package net.kernelpanicsoft.archie.gui.composables.input

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import net.kernelpanicsoft.archie.gui.interaction.MutableInteractionSource
import net.kernelpanicsoft.archie.gui.interaction.collectIsFocusedAsState
import net.kernelpanicsoft.archie.gui.interaction.collectIsHoveredAsState
import net.kernelpanicsoft.archie.gui.interaction.collectIsPressedAsState
import net.kernelpanicsoft.archie.gui.layout.Alignment
import net.kernelpanicsoft.archie.gui.layout.Box
import net.kernelpanicsoft.archie.gui.modifiers.Modifier
import net.kernelpanicsoft.archie.gui.modifiers.input.focusable
import net.kernelpanicsoft.archie.gui.modifiers.input.MouseButton
import net.kernelpanicsoft.archie.gui.modifiers.input.hoverable
import net.kernelpanicsoft.archie.gui.modifiers.input.onKeyEvent
import net.kernelpanicsoft.archie.gui.modifiers.input.pressable
import net.kernelpanicsoft.archie.gui.nodes.UINode
import net.kernelpanicsoft.archie.util.requireMinecraftClient
import net.minecraft.client.Minecraft
import org.lwjgl.glfw.GLFW

private object CursorCache {
    val handCursor: Long by lazy { GLFW.glfwCreateStandardCursor(GLFW.GLFW_HAND_CURSOR) }
}

/** The keys that press a focused widget, the same as in Minecraft. */
private val CLICK_ACTIVATION_KEYS = intArrayOf(GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER, GLFW.GLFW_KEY_SPACE)

private fun setHandCursor(enabled: Boolean) {
    // GLFW calls must happen on the render thread; DisposableEffect callbacks run on the
    // recomposition dispatcher, so hop over via Minecraft's thread-safe task queue.
    requireMinecraftClient.execute {
        val window = requireMinecraftClient.window.window
        GLFW.glfwSetCursor(window, if (enabled) CursorCache.handCursor else 0L)
    }
}

/**
 * Makes its content clickable. It can be focused with the keyboard and pressed with Enter or Space.
 *
 * @param onClick called when it's pressed, with any mouse button unless there's an [onAuxClick]
 * @param enabled whether it can be used
 * @param showHandCursor whether the mouse cursor becomes a hand
 * @param interactionSource reports whether it's hovered, pressed or focused, for use outside [content]
 * @param onAuxClick called when it's pressed with another button than the left. A second modifier for this wouldn't work,
 *   because the press has already been consumed.
 * @param content draws it, given whether it's hovered, pressed and focused
 */
@Composable
fun Clickable(
	onClick: (UINode) -> Unit,
	modifier: Modifier = Modifier,
	enabled: Boolean = true,
	showHandCursor: Boolean = true,
	interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
	onAuxClick: ((UINode, Int) -> Unit)? = null,
	content: @Composable (isHovered: Boolean, isPressed: Boolean, isFocused: Boolean) -> Unit,
) {
    val isHovered by interactionSource.collectIsHoveredAsState()
    val isPressed by interactionSource.collectIsPressedAsState()
    val isFocused by interactionSource.collectIsFocusedAsState()

    DisposableEffect(enabled, isHovered, showHandCursor) {
        if (showHandCursor) setHandCursor(enabled && isHovered)
        onDispose {
            if (showHandCursor) setHandCursor(false)
        }
    }

    Box(
        modifier = Modifier
            .focusable(enabled = enabled, interactionSource = interactionSource)
            .onKeyEvent { node, e ->
                if (enabled && isFocused && e.keyCode in CLICK_ACTIVATION_KEYS) {
                    onClick(node)
                    e.consume(bypassSuperCall = true)
                }
            }
            .hoverable(interactionSource, enabled = enabled)
            .pressable(interactionSource, enabled = enabled) { node, button ->
                if (onAuxClick != null && button != MouseButton.LEFT) onAuxClick(node, button) else onClick(node)
            }
            .then(modifier),
        contentAlignment = Alignment.Center,
    ) {
        content(isHovered, isPressed, isFocused)
    }
}
