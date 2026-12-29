package net.kernelpanicsoft.archie.client.model

import net.minecraft.world.level.block.entity.BlockEntity
import net.neoforged.neoforge.client.model.data.ModelData
import net.neoforged.neoforge.client.model.data.ModelProperty

/**
 * Puts the data of a [ModelDataSource] into NeoForge's model data. Separate from [ArchieModels], because block entities use
 * it on a server too, where the model classes don't exist.
 */
object ArchieModelData {
	/** Where a [ModelDataSource]'s answer is kept in a block's model data. */
	@JvmField
	val PROPERTY = ModelProperty<Any>()

	/** [blockEntity]'s model data: its [ModelDataSource]'s answer under [PROPERTY], or nothing. */
	@JvmStatic
	fun of(blockEntity: BlockEntity): ModelData {
		val data = (blockEntity as? ModelDataSource<*>)?.modelData() ?: return ModelData.EMPTY
		return ModelData.of(PROPERTY, data)
	}
}
