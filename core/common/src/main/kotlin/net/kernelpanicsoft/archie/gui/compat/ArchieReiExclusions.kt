package net.kernelpanicsoft.archie.gui.compat

import me.shedaniel.math.Rectangle
import me.shedaniel.rei.api.client.plugins.REIClientPlugin
import me.shedaniel.rei.api.client.registry.screen.ExclusionZones
import net.kernelpanicsoft.archie.gui.composables.containers.CanvasExclusions
import net.minecraft.client.gui.screens.Screen

/**
 * REI's half of [ArchieEmiExclusions] - see that class for why a canvas has to claim its own space.
 *
 * Registered against [Screen] so every mod using a canvas is covered without writing this again.
 */
open class ArchieReiExclusions : REIClientPlugin {
	override fun registerExclusionZones(zones: ExclusionZones) {
		zones.register(Screen::class.java) { screen ->
			CanvasExclusions.boundsIn(screen).map { Rectangle(it[0], it[1], it[2], it[3]) }
		}
	}
}
