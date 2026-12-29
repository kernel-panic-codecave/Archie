package net.kernelpanicsoft.archie.gui.modifiers

import net.kernelpanicsoft.archie.gui.layout.IntCoordinates

/**
 * Calls [onGloballyPositioned] with the node's position on the screen whenever it's placed. With several on one node, all
 * are called.
 *
 * @property merged whether this one combines several, set by [mergeWith]
 * @property onGloballyPositioned called with the position
 */
class OnGloballyPositionedModifier(
	val merged: Boolean = false,
	val onGloballyPositioned: (IntCoordinates) -> Unit
) : Modifier.Element<OnGloballyPositionedModifier>
{
	override fun mergeWith(other: OnGloballyPositionedModifier): OnGloballyPositionedModifier = OnGloballyPositionedModifier(merged = true) { position ->
		if (!other.merged)
			onGloballyPositioned(position)
		other.onGloballyPositioned(position)
	}

}

/**
 * Registers [onGloballyPositioned] to be called with the node's absolute screen coordinates
 * every time it is placed (e.g. on layout changes).
 */
fun Modifier.onGloballyPositioned(onGloballyPositioned: (IntCoordinates) -> Unit) = this then OnGloballyPositionedModifier(onGloballyPositioned = onGloballyPositioned)
