package net.kernelpanicsoft.archie.test

import dev.architectury.registry.menu.ExtendedMenuProvider
import net.kernelpanicsoft.archie.block.entity.NBTBlockEntity
import net.kernelpanicsoft.archie.serialization.Sync
import net.kernelpanicsoft.archie.serialization.field
import net.minecraft.core.BlockPos
import net.minecraft.network.FriendlyByteBuf
import net.minecraft.network.chat.Component
import net.minecraft.world.entity.player.Inventory
import net.minecraft.world.entity.player.Player
import net.minecraft.world.inventory.AbstractContainerMenu
import net.minecraft.world.level.Level
import net.minecraft.world.level.block.state.BlockState

class TestTile(pos: BlockPos, blockState: BlockState) : NBTBlockEntity(TileRegistry.TestTile, pos, blockState), ExtendedMenuProvider
{
	@Sync
	var test by stringField()

	val items by itemField(27 * 2)

	@Sync
	val energy by energyField(100)

	@Sync
	var note by field<String?> { null }

	override fun createMenu(i: Int, inventory: Inventory, player: Player): AbstractContainerMenu
	{
		return TestMenu(i, inventory, this)
	}

	override fun getDisplayName(): Component
	{
		return blockState.block.name
	}

	override fun saveExtraData(buf: FriendlyByteBuf)
	{
		buf.writeBlockPos(blockPos)
	}
	var tick = 0
	fun tick(level: Level, blockPos: BlockPos, blockState: BlockState)
	{
		if (level.isClientSide) return
		if (tick++ % 20 != 0) return
	}

	companion object
	{
		fun tick(level: Level, blockPos: BlockPos, blockState: BlockState, tile: TestTile) = tile.tick(level, blockPos, blockState)
	}

}