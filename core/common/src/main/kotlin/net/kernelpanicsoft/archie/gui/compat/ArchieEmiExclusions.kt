package net.kernelpanicsoft.archie.gui.compat

import dev.emi.emi.api.EmiPlugin
import dev.emi.emi.api.EmiRegistry
import dev.emi.emi.api.widget.Bounds
import net.kernelpanicsoft.archie.gui.composables.containers.CanvasExclusions

/**
 * Keeps EMI from placing its buttons over a
 * [PannableCanvas][net.kernelpanicsoft.archie.gui.composables.containers.PannableCanvas], where they would take
 * its clicks. Works for every mod's canvases. Only loaded if EMI is installed.
 */
open class ArchieEmiExclusions : EmiPlugin {
	override fun register(registry: EmiRegistry) {
		// Generic, because a canvas can be in any mod's screen and the other overload takes a single class.
		registry.addGenericExclusionArea { screen, consumer ->
			for (bounds in CanvasExclusions.boundsIn(screen)) {
				consumer.accept(Bounds(bounds[0], bounds[1], bounds[2], bounds[3]))
			}
		}
	}
}
