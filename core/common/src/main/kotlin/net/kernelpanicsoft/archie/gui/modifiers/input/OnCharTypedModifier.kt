package net.kernelpanicsoft.archie.gui.modifiers.input

import net.kernelpanicsoft.archie.gui.nodes.UINode
import net.kernelpanicsoft.archie.gui.modifiers.Modifier

/**
 * Handles typed characters. With several on one node, they're called in order until one consumes the event.
 *
 * @property onEvent called with the node and the event
 */
data class OnCharTypedModifier(
	val onEvent: (UINode, CharEvent) -> Unit,
) : Modifier.Element<OnCharTypedModifier> {

    override fun mergeWith(other: OnCharTypedModifier): OnCharTypedModifier =
        OnCharTypedModifier { node, event ->
            onEvent(node, event)
            if (!event.isConsumed) other.onEvent(node, event)
        }
}

/** Calls [onEvent] when a character is typed. */
fun Modifier.onCharTyped(onEvent: (UINode, CharEvent) -> Unit): Modifier =
    this then OnCharTypedModifier(onEvent)
