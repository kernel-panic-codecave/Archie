package net.kernelpanicsoft.archie.transfer

import earth.terrarium.common_storage_lib.storage.base.UpdateManager
import net.kernelpanicsoft.archie.gui.ComposeContainerMenuBase
import net.minecraft.world.SimpleContainer
import net.minecraft.world.entity.player.Player
import net.minecraft.world.inventory.Slot
import net.minecraft.world.item.ItemStack
import java.util.function.Predicate

/**
 * A menu slot for a slot of an [ArchieItemStorage]. [ComposeContainerMenuBase] creates these.
 *
 * @param filter which items the player may put in
 */
class ArchieItemMenuSlot(
	private val storage: ArchieItemStorage,
	val filter: Predicate<ItemStack> = Predicate { true },
	slot: Int, x: Int, y: Int,
	private val owningMenu: ComposeContainerMenuBase<*>,
) : Slot(SimpleContainer(0), slot, x, y)
{
	override fun isActive(): Boolean = owningMenu.isSlotVisible(index)


	override fun getItem(): ItemStack
	{
		val slot = storage[containerSlot]
		return slot.getItem()
	}

	override fun set(stack: ItemStack)
	{
		val slot = storage[containerSlot]
		slot.set(stack)
		setChanged()
	}

	override fun getMaxStackSize(): Int
	{
		val slot = storage[containerSlot]
		return slot.getMaxStackSize()
	}

	override fun setChanged()
	{
		UpdateManager.batch(storage)
	}

	override fun remove(amount: Int): ItemStack
	{
		val slot = storage[containerSlot]
		val ret = slot.remove(amount)
		setChanged()
		return ret
	}

	override fun mayPlace(stack: ItemStack): Boolean
	{
		return filter.test(stack)
	}

	/**
	 * Whether the player may take items out. Minecraft's version also requires that the item could be put back,
	 * which is never true for an output slot, and recipe viewers would then refuse to take items from it.
	 */
	override fun allowModification(player: Player): Boolean = mayPickup(player)
}