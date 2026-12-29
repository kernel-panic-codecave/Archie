package net.kernelpanicsoft.archie.gui.modifiers

import net.kernelpanicsoft.archie.gui.layout.Size

/**
 * Calls [onSizeChanged] when the node's size changes. With several on one node, all are called.
 *
 * @property merged whether this one combines several, set by [mergeWith]
 * @property onSizeChanged called with the new size
 */
class OnSizeChangedModifier(
	val merged: Boolean = false,
	val onSizeChanged: (Size) -> Unit
) : Modifier.Element<OnSizeChangedModifier> {
	override fun mergeWith(other: OnSizeChangedModifier) = OnSizeChangedModifier(merged = true) { size ->
		if (!other.merged)
			onSizeChanged(size)
		other.onSizeChanged(size)
	}
}

/** Notifies callback of any size changes to element. */
fun Modifier.onSizeChanged(onSizeChanged: (Size) -> Unit) = this then OnSizeChangedModifier(onSizeChanged = onSizeChanged)
