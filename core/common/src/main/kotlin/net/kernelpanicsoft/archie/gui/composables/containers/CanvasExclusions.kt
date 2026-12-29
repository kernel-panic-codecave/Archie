package net.kernelpanicsoft.archie.gui.composables.containers

import net.minecraft.client.gui.screens.Screen

/**
 * Every [PannableCanvas] on screen, so that EMI, JEI and REI can be told not to place their buttons over them.
 * Client only, and only used on the render thread.
 */
object CanvasExclusions {
	private val active = LinkedHashMap<Screen, MutableSet<PannableCanvasState>>()

	/** Adds a canvas that's being shown in [screen]. */
	fun register(screen: Screen, state: PannableCanvasState) {
		active.getOrPut(screen) { LinkedHashSet() } += state
	}

	/** Removes a canvas. */
	fun unregister(screen: Screen, state: PannableCanvasState) {
		val states = active[screen] ?: return
		states -= state
		if (states.isEmpty()) active -= screen
	}

	/**
	 * The area of each canvas in [screen], as `left, top, width, height`. Canvases that haven't been laid out yet
	 * are left out.
	 */
	fun boundsIn(screen: Screen): List<IntArray> =
		active[screen].orEmpty().mapNotNull { it.screenBounds }
}
