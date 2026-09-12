package net.kernelpanicsoft.archie.gui.composables.containers

import net.minecraft.client.gui.screens.Screen

/**
 * Every [PannableCanvas] currently on screen, so a recipe viewer can be told to keep out of them.
 *
 * EMI, JEI and REI all place their own widgets over whatever the screen leaves free, and a canvas
 * is not a vanilla container slot - so as far as they are concerned the space it occupies is free.
 * It is not: a canvas fills that space with its own content and its own controls, and in full screen
 * it fills the *whole* screen. Without this the viewer's buttons sit on top and quietly take the
 * clicks meant for the canvas, which reads as the canvas ignoring them.
 *
 * Held here rather than by each screen because the viewers ask per screen class and a canvas can be
 * nested anywhere inside one - the screen that hosts it often has no idea where it ended up.
 *
 * **Client-only**, and only ever touched from the render thread.
 */
object CanvasExclusions {
	private val active = LinkedHashMap<Screen, MutableSet<PannableCanvasState>>()

	/** Records that [state]'s canvas is mounted in [screen] - called while it is composed. */
	fun register(screen: Screen, state: PannableCanvasState) {
		active.getOrPut(screen) { LinkedHashSet() } += state
	}

	/**
	 * Forgets [state]'s canvas.
	 *
	 * Drops the screen's whole entry once its last canvas is gone, so a screen that has been closed
	 * leaves nothing behind - nothing else tells this object that a screen has ended.
	 */
	fun unregister(screen: Screen, state: PannableCanvasState) {
		val states = active[screen] ?: return
		states -= state
		if (states.isEmpty()) active -= screen
	}

	/**
	 * The rectangles [screen]'s canvases occupy, each as `left, top, width, height`.
	 *
	 * Empty for a screen with no canvas, or one whose canvases have not been laid out yet - a viewer
	 * asking early should simply get no exclusions rather than a rectangle at the origin.
	 */
	fun boundsIn(screen: Screen): List<IntArray> =
		active[screen].orEmpty().mapNotNull { it.screenBounds }
}
