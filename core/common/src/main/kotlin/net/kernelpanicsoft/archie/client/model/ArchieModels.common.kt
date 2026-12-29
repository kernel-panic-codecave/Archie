package net.kernelpanicsoft.archie.client.model

import net.minecraft.client.renderer.RenderType
import net.minecraft.client.renderer.block.model.BakedQuad
import net.minecraft.core.Direction
import net.minecraft.client.resources.model.BakedModel
import net.minecraft.resources.ResourceLocation
import net.minecraft.util.RandomSource
import net.minecraft.world.level.block.entity.BlockEntity
import net.minecraft.world.level.block.state.BlockState
import org.jetbrains.annotations.ApiStatus

/** What [DataModel] needs from each loader. */
expect object ArchieModels {
	/**
	 * Redraws a block after its [ModelDataSource.modelData] has changed. Its chunk section is rebuilt with the next
	 * batch. Only call this when the data really is different: a section that's marked again before it's finished
	 * never gets drawn. Does nothing on the server.
	 */
	fun refresh(blockEntity: BlockEntity)

	/**
	 * A standalone model, or `null` if there's none with this id or models haven't been loaded yet. See
	 * [CustomModelRegistry][net.kernelpanicsoft.archie.registries.CustomModelRegistry].
	 */
	fun standalone(id: ResourceLocation): BakedModel?

	/** The chunk layers [model] draws [state] in, as this loader decides them. */
	fun renderTypesOf(model: BakedModel, state: BlockState, random: RandomSource): List<RenderType>

	/**
	 * The quads of [model].
	 *
	 * @param side the side whose quads to get, or `null` for those that are never culled
	 * @param renderType the layer to get them for, or `null` for every layer
	 */
	fun quadsOf(model: BakedModel, state: BlockState, side: Direction?, random: RandomSource, renderType: RenderType?): List<BakedQuad>

	/** [model] behind this loader's adapter, which hands it its block entity's data. */
	@ApiStatus.Internal
	fun <T : Any> adapt(model: DataModel<T>): BakedModel
}
