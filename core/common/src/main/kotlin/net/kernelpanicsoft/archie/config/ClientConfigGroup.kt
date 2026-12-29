package net.kernelpanicsoft.archie.config

import net.minecraft.client.gui.screens.Screen

/** Builds the config screen of a [ConfigGroup]. See [buildNodeListScreen]. */
class ClientConfigGroup(internal val group: ConfigGroup)
{
	fun buildGroupScreen(parent: Screen): Screen = buildNodeListScreen(group.title, group.children, parent)
}
