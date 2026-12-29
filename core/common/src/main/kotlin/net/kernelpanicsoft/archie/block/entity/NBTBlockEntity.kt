package net.kernelpanicsoft.archie.block.entity

import net.kernelpanicsoft.archie.serialization.NBTHolder
import net.minecraft.core.BlockPos
import net.minecraft.core.HolderLookup
import net.minecraft.nbt.CompoundTag
import net.minecraft.network.protocol.Packet
import net.minecraft.network.protocol.game.ClientGamePacketListener
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket
import net.minecraft.world.level.block.entity.BlockEntity
import net.minecraft.world.level.block.entity.BlockEntityType
import net.minecraft.world.level.block.state.BlockState

/**
 * A [BlockEntity] that saves and loads its fields for you. Declare them with the functions of
 * [NBTHolder]:
 * ```kotlin
 * class MyBlockEntity(pos: BlockPos, state: BlockState) : NBTBlockEntity(MY_TYPE, pos, state) {
 *     @Sync
 *     var energy by intField()
 *     var label by stringField { "default" }
 *     val items by itemField(9)
 * }
 * ```
 *
 * Setting a field calls [setChanged]. Fields marked [Sync][net.kernelpanicsoft.archie.serialization.Sync]
 * are also sent to clients tracking the block entity.
 */
abstract class NBTBlockEntity(type: BlockEntityType<*>, pos: BlockPos, blockState: BlockState) : BlockEntity(
	type, pos,
	blockState
), NBTHolder by NBTHolder.create()
{
	override fun loadAdditional(compoundTag: CompoundTag, provider: HolderLookup.Provider)
	{
		super.loadAdditional(compoundTag, provider)
		loadFromTag(compoundTag)
	}

	override fun saveAdditional(compoundTag: CompoundTag, provider: HolderLookup.Provider)
	{
		super.saveAdditional(compoundTag, provider)
		saveToTag(compoundTag)
	}

	/** The synced fields, see [NBTHolder.getSyncTag]. */
	override fun getUpdateTag(provider: HolderLookup.Provider): CompoundTag
	{
		return getSyncTag()
	}

	/** A packet carrying [getUpdateTag]. */
	override fun getUpdatePacket(): Packet<ClientGamePacketListener>?
	{
		return ClientboundBlockEntityDataPacket.create(this)
	}
}