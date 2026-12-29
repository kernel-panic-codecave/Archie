package net.kernelpanicsoft.archie.gui.item

import kotlinx.serialization.KSerializer
import net.kernelpanicsoft.archie.gui.ComposeContainerMenuBase
import net.kernelpanicsoft.archie.gui.blockentity.BlockEntityStatePacket
import net.kernelpanicsoft.archie.gui.blockentity.toSerializedValue
import net.kernelpanicsoft.archie.networking.ArchieNetworkChannel
import net.kernelpanicsoft.archie.serialization.NBTHolder
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.entity.player.Inventory
import net.minecraft.world.entity.player.Player
import net.minecraft.world.inventory.MenuType

/**
 * A menu for an item with contents of its own, such as a backpack. It closes by itself when
 * [itemAccess] says the item is gone. See [ComposeContainerMenuBase] for how slots work.
 * ```kotlin
 * class BagMenu(id: Int, inventory: Inventory, access: ItemContainerAccess) :
 *     ComposeItemContainerMenu<BagMenu>(MyMenus.BAG, id, inventory, access) {
 *     @Sync
 *     var progress by holder.intField()
 *
 *     private val items by holder.itemField(27)
 *
 *     override fun registerSlotHandlers() {
 *         handler("items", items)
 *     }
 * }
 * ```
 *
 * @param SELF the menu's own class
 * @param type the registered menu type
 * @param id the container id the menu was opened with
 * @param playerInventory the inventory of the player opening the menu
 * @param itemAccess finds the item and decides whether the menu may stay open
 */
abstract class ComposeItemContainerMenu<SELF : ComposeItemContainerMenu<SELF>>(
	type: MenuType<SELF>,
	id: Int,
	playerInventory: Inventory,
	protected val itemAccess: ItemContainerAccess,
) : ComposeContainerMenuBase<SELF>(type, id, playerInventory), SyncedItemHolder {

	/** The menu's [Sync][net.kernelpanicsoft.archie.serialization.Sync] fields as Compose state. */
	val itemState: ComposeItemState = ComposeItemState(containerId)

	/**
	 * The item's stored fields. Declare the menu's own with it, e.g. `var progress by holder.intField()`.
	 *
	 * It belongs to the stack that was there when the menu was opened, even if another replaces it.
	 */
	protected val holder: NBTHolder = NBTHolder.item(itemAccess.getStack())

	/** Fields changed since the last [tickSync], ready to send. */
	private val dirtyUpdates = mutableMapOf<String, BlockEntityStatePacket.SerializedValue>()

	/** Reads the current value of each synced field again, see [resendProperty]. */
	private val currentValues = mutableMapOf<String, () -> BlockEntityStatePacket.SerializedValue>()

	init
	{
		// Not in the base class's init, which runs before `itemAccess` is assigned.
		onMenuOpened()
	}

	override fun onMenuOpened()
	{
		if (!level.isClientSide)
			ItemStateManager.register(this)
	}

	override fun onMenuClosed(player: Player)
	{
		if (!level.isClientSide)
			ItemStateManager.unregister(this)
	}

	@Suppress("UNCHECKED_CAST")
	override fun <T> registerSyncedProperty(name: String, serializer: KSerializer<T>)
	{
		// The server needs this to read edits from the client. It can't wait for the first write, as there
		// may never be one when the stack already has a value.
		itemState.propertySerializers[name] = serializer as KSerializer<out Any>
	}

	override fun <T> onSyncedPropertyChanged(name: String, serializer: KSerializer<T>, value: T)
	{
		currentValues[name] = { value.toSerializedValue(serializer) }
		dirtyUpdates[name] = value.toSerializedValue(serializer)
	}

	/**
	 * Stores a value sent by the client and marks it to be sent back.
	 *
	 * @param name the name the field is saved under
	 * @param serializer writes the value
	 */
	internal fun <T> applyRemoteUpdate(name: String, serializer: KSerializer<T>, value: T)
	{
		holder.updateProperty(name, serializer, value)
		onSyncedPropertyChanged(name, serializer, value)
	}

	/** Sends the current value of a field to the client again, after refusing an edit. */
	internal fun resendProperty(name: String)
	{
		currentValues[name]?.let { dirtyUpdates[name] = it() }
	}

	/**
	 * Closes the menu if its item is gone, otherwise sends the fields that have changed. [ItemStateManager]
	 * calls this every server tick.
	 */
	internal fun tickSync(currentTick: Long)
	{
		if (!itemAccess.stillValid(player))
		{
			player.closeContainer()
			return
		}
		if (dirtyUpdates.isEmpty()) return
		val packet = ItemStatePacket(containerId, dirtyUpdates.toMap(), currentTick)
		dirtyUpdates.clear()
		(player as? ServerPlayer)?.let { ArchieNetworkChannel.toPlayers(listOf(it), packet) }
	}

	override fun stillValid(player: Player): Boolean = itemAccess.stillValid(player)

	/** Locks the slot holding the item itself while the menu is open. */
	override fun isPlayerSlotExcluded(index: Int): Boolean =
		(itemAccess as? PlayerInventoryItemAccess)?.slot == index
}
