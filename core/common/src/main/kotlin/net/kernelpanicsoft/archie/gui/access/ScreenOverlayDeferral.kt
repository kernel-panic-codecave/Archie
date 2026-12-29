package net.kernelpanicsoft.archie.gui.access

import net.minecraft.client.gui.GuiGraphics
import net.minecraft.world.item.ItemStack

/**
 * Lets a container screen draw the slot highlight and the carried item itself, after its layers.
 *
 * Minecraft draws both along with the slots, so an open modal would cover them. A higher Z doesn't help,
 * because depth testing is off by the time layers are drawn (see `AbstractContainerScreenDepthMixin`). If
 * [defersScreenOverlays] returns `true`, the mixins hold them back and the screen has to draw them, using
 * [DeferredSlotHighlights] and [DeferredFloatingItems].
 */
interface ScreenOverlayDeferral {
    /** Whether this screen will draw the held-back overlays itself. Asked once per draw of each. */
    fun defersScreenOverlays(): Boolean
}

/**
 * Draws slot highlights that were held back, see [ScreenOverlayDeferral]. Implemented by each loader's own
 * mixin, as they call different methods.
 */
interface DeferredSlotHighlights {
    /** Draws the highlights held back this frame and forgets them. */
    fun archieDrawDeferredSlotHighlights(guiGraphics: GuiGraphics)
}

/** The replay half of [ScreenOverlayDeferral] for the carried, dragged and snapping-back items. */
interface DeferredFloatingItems {
    /** Draws the items held back this frame and forgets them. */
    fun archieDrawDeferredFloatingItems(guiGraphics: GuiGraphics)
}

/** An item that was held back: the carried stack, one being split, or one returning to its slot. */
data class FloatingItemDraw(val stack: ItemStack, val x: Int, val y: Int, val text: String?)
