package net.kernelpanicsoft.archie.client.model

import net.minecraft.client.Minecraft
import net.minecraft.client.renderer.RenderType
import net.minecraft.client.resources.model.ModelResourceLocation
import net.minecraft.resources.ResourceLocation
import net.minecraft.client.renderer.block.model.BakedQuad
import net.minecraft.client.resources.model.BakedModel
import net.minecraft.core.BlockPos
import net.minecraft.core.Direction
import net.minecraft.util.RandomSource
import net.minecraft.world.level.BlockAndTintGetter
import net.minecraft.world.level.block.Block
import net.minecraft.world.level.block.entity.BlockEntity
import net.minecraft.world.level.block.state.BlockState
import net.neoforged.neoforge.client.ChunkRenderTypeSet
import net.neoforged.neoforge.client.model.data.ModelData

/**
 * NeoForge's [ArchieModels]: a [DataModel]'s data travels as NeoForge model data under
 * [ArchieModelData.PROPERTY].
 */
actual object ArchieModels {
	actual fun refresh(blockEntity: BlockEntity) {
		val level = blockEntity.level ?: return
		if (!level.isClientSide) return
		blockEntity.requestModelDataUpdate()
		val state = blockEntity.blockState
		level.sendBlockUpdated(blockEntity.blockPos, state, state, Block.UPDATE_CLIENTS)
	}

	actual fun standalone(id: ResourceLocation): BakedModel? {
		val manager = Minecraft.getInstance().modelManager
		return manager.getModel(ModelResourceLocation(id, ModelResourceLocation.STANDALONE_VARIANT)).takeUnless { it === manager.missingModel }
	}

	actual fun renderTypesOf(model: BakedModel, state: BlockState, random: RandomSource): List<RenderType> =
		model.getRenderTypes(state, random, ModelData.EMPTY).asList()

	actual fun quadsOf(model: BakedModel, state: BlockState, side: Direction?, random: RandomSource, renderType: RenderType?): List<BakedQuad> =
		model.getQuads(state, side, random, ModelData.EMPTY, renderType)

	actual fun <T : Any> adapt(model: DataModel<T>): BakedModel = Adapter(model)

	/** A [DataModel] answering NeoForge's model-data questions from [ArchieModelData.PROPERTY]. */
	private class Adapter<T : Any>(private val model: DataModel<T>) : BakedModel by model {
		override fun getQuads(state: BlockState?, side: Direction?, rand: RandomSource, data: ModelData, renderType: RenderType?): List<BakedQuad> =
			model.quads(state, side, rand, model.dataOf(data.get(ArchieModelData.PROPERTY)), renderType)

		override fun getRenderTypes(state: BlockState, rand: RandomSource, data: ModelData): ChunkRenderTypeSet =
			ChunkRenderTypeSet.of(model.renderTypes(state, rand, model.dataOf(data.get(ArchieModelData.PROPERTY))))

		override fun getModelData(level: BlockAndTintGetter, pos: BlockPos, state: BlockState, modelData: ModelData): ModelData = modelData
	}
}
