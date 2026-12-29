package net.kernelpanicsoft.archie.config

import net.minecraft.client.gui.screens.Screen

/**
 * Builds the config screen of a [ConfigContainer]: a list of its configs, or the config itself if there's
 * only one to show. See [buildNodeListScreen].
 */
class ClientConfigContainer(internal var container: ConfigContainer)
{
	fun buildConfigContainer(parent: Screen): Screen = buildNodeListScreen(container.title, container.children, parent)

	/** Registers this spec's config screen with the platform's mod-list UI, client-side only. */
	fun initClient() = container.mod.registerConfigurationScreen(::buildConfigContainer)
}
