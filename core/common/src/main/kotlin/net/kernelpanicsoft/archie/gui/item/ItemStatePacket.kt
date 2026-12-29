package net.kernelpanicsoft.archie.gui.item

import kotlinx.serialization.Serializable
import net.kernelpanicsoft.archie.gui.blockentity.BlockEntityStatePacket

/**
 * Tells a client about changed fields of its open item menu.
 *
 * @property containerId the menu's container id. The packet is ignored if another menu is open by then.
 * @property updates the new values by field name
 * @property timestamp the server tick it was made on
 */
@Serializable
data class ItemStatePacket(
	val containerId: Int,
	val updates: Map<String, BlockEntityStatePacket.SerializedValue> = emptyMap(),
	val timestamp: Long = 0,
) {
	companion object {
		/** A packet with a single field. */
		fun singleUpdate(
			containerId: Int,
			propertyName: String,
			value: BlockEntityStatePacket.SerializedValue,
			timestamp: Long = 0,
		): ItemStatePacket = ItemStatePacket(
			containerId = containerId,
			updates = mapOf(propertyName to value),
			timestamp = timestamp,
		)
	}
}
