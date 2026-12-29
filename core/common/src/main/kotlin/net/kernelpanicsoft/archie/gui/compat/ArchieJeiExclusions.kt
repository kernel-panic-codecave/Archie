package net.kernelpanicsoft.archie.gui.compat

import mezz.jei.api.IModPlugin
import mezz.jei.api.JeiPlugin
import mezz.jei.api.registration.IGuiHandlerRegistration
import mezz.jei.api.gui.handlers.IGlobalGuiHandler
import net.kernelpanicsoft.archie.Archie
import net.kernelpanicsoft.archie.gui.composables.containers.CanvasExclusions
import net.minecraft.client.Minecraft
import net.minecraft.client.renderer.Rect2i
import net.minecraft.resources.ResourceLocation

/**
 * Keeps JEI from placing its buttons over a canvas, see [ArchieEmiExclusions]. Registered globally, because a
 * canvas can be in any mod's screen.
 */
@JeiPlugin
class ArchieJeiExclusions : IModPlugin {
	override fun getPluginUid(): ResourceLocation = PLUGIN_ID

	override fun registerGuiHandlers(registration: IGuiHandlerRegistration) {
		registration.addGlobalGuiHandler(object : IGlobalGuiHandler {
			override fun getGuiExtraAreas(): Collection<Rect2i> {
				val screen = Minecraft.getInstance()?.screen ?: return emptyList()
				return CanvasExclusions.boundsIn(screen).map { Rect2i(it[0], it[1], it[2], it[3]) }
			}
		})
	}

	private companion object {
		val PLUGIN_ID: ResourceLocation = ResourceLocation.fromNamespaceAndPath(Archie.MOD_ID, "canvas_exclusions")
	}
}
