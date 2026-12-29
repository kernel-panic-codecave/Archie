package net.kernelpanicsoft.archie.gui.item

import kotlinx.serialization.Serializable
import net.kernelpanicsoft.archie.gui.blockentity.BlockEntityStatePacket

/**
 * Asks the server to change fields of the player's open item menu.
 *
 * @property containerId the menu's container id. The packet is ignored if another menu is open by then.
 * @property updates the new values by field name
 */
@Serializable
data class ItemUpdatePacket(
	val containerId: Int,
	val updates: Map<String, BlockEntityStatePacket.SerializedValue>,
) {
	companion object {
		/** A packet with a single field. */
		fun singleUpdate(
			containerId: Int,
			propertyName: String,
			value: BlockEntityStatePacket.SerializedValue,
		): ItemUpdatePacket = ItemUpdatePacket(
			containerId = containerId,
			updates = mapOf(propertyName to value),
		)
	}
}
