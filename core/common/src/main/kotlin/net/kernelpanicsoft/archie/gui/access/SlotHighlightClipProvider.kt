package net.kernelpanicsoft.archie.gui.access

import net.kernelpanicsoft.archie.gui.layout.IntRect

/**
 * Lets a container screen clip a slot's highlight, for slots that are partly scrolled out of view. `null` hides
 * it completely.
 */
interface SlotHighlightClipProvider {
    /**
     * Returns the sub-rect (in slot-local pixel coordinates) to clip the slot highlight to at
     * screen position [x], [y], or `null` to skip the highlight entirely.
     */
    fun slotHighlightClipRect(x: Int, y: Int): IntRect?
}
