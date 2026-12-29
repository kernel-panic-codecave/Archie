package net.kernelpanicsoft.archie.gui.item

import kotlinx.serialization.KSerializer
import net.kernelpanicsoft.archie.gui.blockentity.accepts
import net.kernelpanicsoft.archie.gui.blockentity.deserialize
import net.kernelpanicsoft.archie.networking.ArchieNetworkChannel

/**
 * Handles the packets that keep item menus in sync: [ItemStatePacket] on the client and
 * [ItemUpdatePacket] on the server. Packets for a menu that's no longer open are ignored,
 * and so are edits to storages.
 */
object ItemStatePacketRegistry {
	/** Registers both handlers with [ArchieNetworkChannel]. */
	fun register() {
		ArchieNetworkChannel.clientbound<ItemStatePacket> { packet, context ->
			val menu = context.player.containerMenu as? ComposeItemContainerMenu<*> ?: return@clientbound
			if (menu.containerId != packet.containerId) return@clientbound
			packet.updates.forEach { (propertyName, value) ->
				menu.itemState.updateProperty(propertyName, value)
			}
		}

		ArchieNetworkChannel.serverbound<ItemUpdatePacket> { packet, context ->
			val menu = context.player.containerMenu as? ComposeItemContainerMenu<*> ?: return@serverbound
			if (menu.containerId != packet.containerId) return@serverbound
			packet.updates.forEach { (propertyName, serializedValue) ->
				val serializer = menu.itemState.propertySerializers[propertyName] ?: return@forEach
				if (!serializer.accepts(serializedValue)) {
					menu.resendProperty(propertyName)
					return@forEach
				}
				val deserializedValue = serializedValue.deserialize(serializer)
				@Suppress("UNCHECKED_CAST")
				menu.applyRemoteUpdate(propertyName, serializer as KSerializer<Any?>, deserializedValue)
			}
		}
	}
}
