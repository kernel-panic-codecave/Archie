package net.kernelpanicsoft.archie.networking

import net.kernelpanicsoft.archie.Archie
import net.kernelpanicsoft.archie.gui.ComposeContainerMenuBase
import net.kernelpanicsoft.archie.gui.blockentity.BlockEntityStatePacketRegistry
import net.kernelpanicsoft.archie.gui.item.ItemStatePacketRegistry
import net.kernelpanicsoft.archie.util.rem

/** The channel for Archie's own packets. Create a [NetworkChannel] of your own for your mod's. */
object ArchieNetworkChannel : NetworkChannel(Archie % "main")
{
	/**
	 * Registers Archie's built-in packet handlers, then [register]s the channel. Called once
	 * from [Archie.init].
	 */
	fun init()
	{
		ComposeContainerMenuBase.register()
		BlockEntityStatePacketRegistry.register()
		ItemStatePacketRegistry.register()
		register()
	}
}