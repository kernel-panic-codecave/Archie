package net.kernelpanicsoft.archie.gui.modifiers.input

import net.kernelpanicsoft.archie.gui.nodes.UINode
import net.kernelpanicsoft.archie.gui.modifiers.Modifier

/**
 * Handles key presses. With several on one node, they're called in order until one consumes the event.
 *
 * @property onEvent called with the node and the event
 */
data class OnKeyEventModifier(
	val onEvent: (UINode, KeyEvent) -> Unit,
) : Modifier.Element<OnKeyEventModifier> {

    override fun mergeWith(other: OnKeyEventModifier): OnKeyEventModifier =
        OnKeyEventModifier { node, event ->
            onEvent(node, event)
            if (!event.isConsumed) other.onEvent(node, event)
        }

    override fun toString(): String = "OnKeyEventModifier()"
}

/** Calls [onEvent] when a key is pressed. */
fun Modifier.onKeyEvent(onEvent: (UINode, KeyEvent) -> Unit): Modifier =
    this then OnKeyEventModifier(onEvent)
