package net.kernelpanicsoft.archie.transfer

import earth.terrarium.common_storage_lib.resources.item.ItemResource
import earth.terrarium.common_storage_lib.storage.base.CommonStorage
import earth.terrarium.common_storage_lib.storage.base.StorageSlot
import earth.terrarium.common_storage_lib.storage.base.UpdateManager
import net.kernelpanicsoft.archie.gui.ComposeContainerMenuBase
import net.minecraft.world.SimpleContainer
import net.minecraft.world.entity.player.Player
import net.minecraft.world.inventory.Slot
import net.minecraft.world.item.ItemStack
import java.util.function.Predicate

/**
 * A menu slot for a slot of any [CommonStorage], such as a filtered view of another storage.
 * [ArchieItemMenuSlot] does this for Archie's own.
 *
 * @param filter which items the player may put in
 */
class CommonStorageMenuSlot(
	private val storage: CommonStorage<ItemResource>,
	val filter: Predicate<ItemStack> = Predicate { true },
	slot: Int, x: Int, y: Int,
	private val owningMenu: ComposeContainerMenuBase<*>,
) : Slot(SimpleContainer(0), slot, x, y)
{
	private val backing: StorageSlot<ItemResource> get() = storage[containerSlot]

	override fun isActive(): Boolean = owningMenu.isSlotVisible(index)

	override fun getItem(): ItemStack
	{
		val slot = backing
		val resource = slot.resource
		if (resource.isBlank || slot.amount <= 0) return ItemStack.EMPTY
		return resource.toStack(slot.amount.coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
	}

	/** Takes out what's in the slot and puts [stack] in. If the storage doesn't accept all of it, the rest is lost. */
	override fun set(stack: ItemStack)
	{
		val slot = backing
		val held = slot.resource
		if (!held.isBlank && slot.amount > 0) slot.extract(held, slot.amount, false)
		if (!stack.isEmpty) slot.insert(ItemResource.of(stack), stack.count.toLong(), false)
		setChanged()
	}

	override fun getMaxStackSize(): Int = backing.getLimit(backing.resource).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()

	override fun getMaxStackSize(stack: ItemStack): Int =
		backing.getLimit(ItemResource.of(stack)).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()

	/** Only needed for storages that save when told to. Others do so when items are inserted or extracted. */
	override fun setChanged()
	{
		(storage as? UpdateManager<*>)?.let { UpdateManager.batch(it) }
	}

	override fun remove(amount: Int): ItemStack
	{
		val slot = backing
		val resource = slot.resource
		if (resource.isBlank || amount <= 0) return ItemStack.EMPTY
		val taken = slot.extract(resource, amount.toLong(), false)
		if (taken <= 0) return ItemStack.EMPTY
		setChanged()
		return resource.toStack(taken.toInt())
	}

	override fun mayPlace(stack: ItemStack): Boolean =
		filter.test(stack) && backing.isResourceValid(ItemResource.of(stack))

	/** Whether the player may take items out, see [ArchieItemMenuSlot.allowModification]. */
	override fun allowModification(player: Player): Boolean = mayPickup(player)
}
