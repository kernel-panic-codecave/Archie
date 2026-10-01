package net.kernelpanicsoft.archie.client.model

import net.minecraft.client.renderer.RenderType
import net.minecraft.client.resources.model.BakedModel
import net.minecraft.resources.ResourceLocation
import net.minecraft.util.RandomSource
import net.minecraft.world.level.block.entity.BlockEntity
import net.minecraft.world.level.block.state.BlockState
import org.jetbrains.annotations.ApiStatus

/** What a model drawing from its block entity needs of whichever loader is running - see [DataModel]. */
expect object ArchieModels {
	/**
	 * Redraws [blockEntity]'s block from what its [ModelDataSource] answers now, by rebuilding its
	 * chunk section with the next batch rather than on the spot. Call it on the client when that
	 * answer has changed - not on every sync, since a section marked again before its rebuild
	 * finishes is never drawn. A no-op on the server.
	 */
	fun refresh(blockEntity: BlockEntity)

	/**
	 * The baked model loaded standalone as [id] - see
	 * [net.kernelpanicsoft.archie.registries.CustomModelRegistry] - or `null` before models are
	 * baked or where none was loaded. Each loader files standalone models under its own key; this
	 * finds it either way.
	 */
	fun standalone(id: ResourceLocation): BakedModel?

	/** The chunk layers [model] draws [state] in, as this loader decides them. */
	fun renderTypesOf(model: BakedModel, state: BlockState, random: RandomSource): List<RenderType>

	/** [model] behind this loader's adapter, which hands it its block entity's data. */
	@ApiStatus.Internal
	fun <T : Any> adapt(model: DataModel<T>): BakedModel
}
