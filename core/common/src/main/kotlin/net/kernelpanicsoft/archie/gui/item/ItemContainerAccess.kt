package net.kernelpanicsoft.archie.gui.item

import net.minecraft.world.entity.player.Player
import net.minecraft.world.item.Item
import net.minecraft.world.item.ItemStack

/** Finds the item an open [ComposeItemContainerMenu] belongs to. */
interface ItemContainerAccess
{
	/** The item's current stack. Look it up on every call, since the stack in a slot can be replaced. */
	fun getStack(): ItemStack

	/** Whether [player] may keep the menu open. */
	fun stillValid(player: Player): Boolean
}

/**
 * An item in a player's inventory.
 *
 * @param player the player holding it
 * @property slot its inventory slot: 0-8 for the hotbar, 9-35 for the rest
 * @param expectedItem the menu closes when the slot no longer holds this item
 */
class PlayerInventoryItemAccess(
	private val player: Player,
	val slot: Int,
	private val expectedItem: Item,
) : ItemContainerAccess
{
	override fun getStack(): ItemStack = player.inventory.getItem(slot)

	override fun stillValid(player: Player): Boolean =
		player === this.player && getStack().`is`(expectedItem)
}
