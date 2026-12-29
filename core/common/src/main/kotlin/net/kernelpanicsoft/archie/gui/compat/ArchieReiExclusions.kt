package net.kernelpanicsoft.archie.gui.compat

import me.shedaniel.math.Rectangle
import me.shedaniel.rei.api.client.plugins.REIClientPlugin
import me.shedaniel.rei.api.client.registry.screen.ExclusionZones
import net.kernelpanicsoft.archie.gui.composables.containers.CanvasExclusions
import net.minecraft.client.gui.screens.Screen

/**
 * Keeps REI from placing its buttons over a canvas, see [ArchieEmiExclusions]. Registered for [Screen], because
 * a canvas can be in any mod's screen.
 */
open class ArchieReiExclusions : REIClientPlugin {
	override fun registerExclusionZones(zones: ExclusionZones) {
		zones.register(Screen::class.java) { screen ->
			CanvasExclusions.boundsIn(screen).map { Rectangle(it[0], it[1], it[2], it[3]) }
		}
	}
}
