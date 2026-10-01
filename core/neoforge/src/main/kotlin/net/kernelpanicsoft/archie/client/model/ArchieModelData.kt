package net.kernelpanicsoft.archie.client.model

import net.minecraft.world.level.block.entity.BlockEntity
import net.neoforged.neoforge.client.model.data.ModelData
import net.neoforged.neoforge.client.model.data.ModelProperty

/**
 * How a [ModelDataSource]'s answer rides in NeoForge model data. Kept apart from [ArchieModels]
 * because every block entity reaches it, on a dedicated server too, where nothing of a model may be
 * loaded.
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
