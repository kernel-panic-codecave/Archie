package net.kernelpanicsoft.archie.client.model

import net.fabricmc.fabric.api.renderer.v1.RendererAccess
import net.fabricmc.fabric.api.renderer.v1.material.BlendMode
import net.fabricmc.fabric.api.renderer.v1.render.RenderContext
import net.minecraft.client.Minecraft
import net.minecraft.client.renderer.ItemBlockRenderTypes
import net.minecraft.client.renderer.RenderType
import net.minecraft.client.renderer.block.model.BakedQuad
import net.minecraft.client.resources.model.BakedModel
import net.minecraft.core.BlockPos
import net.minecraft.resources.ResourceLocation
import net.minecraft.core.Direction
import net.minecraft.util.RandomSource
import net.minecraft.world.level.BlockAndTintGetter
import net.minecraft.world.level.block.Block
import net.minecraft.world.level.block.entity.BlockEntity
import net.minecraft.world.level.block.state.BlockState
import java.util.function.Supplier

/**
 * Fabric's [ArchieModels]: a [DataModel]'s data travels as Fabric render data, which the block
 * entity mixin answers from its [ModelDataSource], and the model is drawn through the renderer API.
 */
actual object ArchieModels {
	/** Every face a quad can be culled against, then the quads culled against none. */
	private val FACES: List<Direction?> = Direction.entries + null

	actual fun refresh(blockEntity: BlockEntity) {
		val level = blockEntity.level ?: return
		if (!level.isClientSide) return
		val state = blockEntity.blockState
		level.sendBlockUpdated(blockEntity.blockPos, state, state, Block.UPDATE_CLIENTS)
	}

	actual fun standalone(id: ResourceLocation): BakedModel? {
		val manager = Minecraft.getInstance().modelManager
		return manager.getModel(id)?.takeUnless { it === manager.missingModel }
	}

	actual fun renderTypesOf(model: BakedModel, state: BlockState, random: RandomSource): List<RenderType> =
		if (model is Adapter<*>) model.model.renderTypes(state, random, null) else listOf(ItemBlockRenderTypes.getChunkRenderType(state))

	actual fun quadsOf(model: BakedModel, state: BlockState, side: Direction?, random: RandomSource, renderType: RenderType?): List<BakedQuad> =
		if (model is Adapter<*>) model.model.quads(state, side, random, null, renderType) else model.getQuads(state, side, random)

	actual fun <T : Any> adapt(model: DataModel<T>): BakedModel = Adapter(model)

	/** A [DataModel] drawn through the renderer API with its block entity's render data. */
	private class Adapter<T : Any>(val model: DataModel<T>) : BakedModel by model {
		override fun isVanillaAdapter(): Boolean = false

		override fun emitBlockQuads(
			blockView: BlockAndTintGetter,
			state: BlockState,
			pos: BlockPos,
			randomSupplier: Supplier<RandomSource>,
			context: RenderContext,
		) {
			val data = model.dataOf(blockView.getBlockEntityRenderData(pos))
			val emitter = context.emitter
			val finder = RendererAccess.INSTANCE.renderer?.materialFinder()
			for (renderType in model.renderTypes(state, randomSupplier.get(), data)) {
				val material = finder?.clear()?.blendMode(BlendMode.fromRenderLayer(renderType))?.find()
				for (face in FACES) {
					for (quad in model.quads(state, face, randomSupplier.get(), data, renderType)) {
						emitter.fromVanilla(quad, material, face)
						emitter.emit()
					}
				}
			}
		}
	}
}
