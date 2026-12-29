package net.kernelpanicsoft.archie.gui.modifiers

/**
 * Keeps the parts of a node's children that are outside it from being clicked or hovered. It doesn't affect drawing.
 *
 * Containers that cut off their content need this as well as a scissor, which only hides it. Something scrolled out of
 * view would otherwise take the clicks of whatever is there instead.
 */
class ClipToBoundsModifier : Modifier.Element<ClipToBoundsModifier> {
	override fun mergeWith(other: ClipToBoundsModifier) = this
}

/** Keeps the parts of this node's children that are outside it from being clicked, see [ClipToBoundsModifier]. */
fun Modifier.clipToBounds() = this then ClipToBoundsModifier()
