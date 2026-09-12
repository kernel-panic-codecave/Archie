package net.kernelpanicsoft.archie.gui.compat

import dev.emi.emi.api.EmiPlugin
import dev.emi.emi.api.EmiRegistry
import dev.emi.emi.api.widget.Bounds
import net.kernelpanicsoft.archie.gui.composables.containers.CanvasExclusions

/**
 * Tells EMI to keep its own widgets out of whatever a [net.kernelpanicsoft.archie.gui.composables.containers.PannableCanvas]
 * currently occupies.
 *
 * A canvas is not a vanilla slot, so as far as EMI is concerned the space it fills is free to put
 * buttons over - and those buttons then take the clicks meant for the canvas, which reads as the
 * canvas ignoring them. Taken full screen, the canvas owns the entire screen and there is nowhere
 * EMI can sit that is not in the way.
 *
 * Registered generically rather than against a particular screen class, because this is Archie's
 * answer on behalf of every mod that uses a canvas - none of which should have to write this again.
 *
 * Loaded only when EMI is installed: EMI's own discovery is what constructs it, so nothing here is
 * touched otherwise.
 */
open class ArchieEmiExclusions : EmiPlugin {
	override fun register(registry: EmiRegistry) {
		// The *generic* handler, not the class-keyed one: that overload matches a single screen
		// class, and a canvas belongs to whichever screen a consuming mod put it in. This is asked
		// on every screen and answers from whatever is actually mounted.
		registry.addGenericExclusionArea { screen, consumer ->
			for (bounds in CanvasExclusions.boundsIn(screen)) {
				consumer.accept(Bounds(bounds[0], bounds[1], bounds[2], bounds[3]))
			}
		}
	}
}
