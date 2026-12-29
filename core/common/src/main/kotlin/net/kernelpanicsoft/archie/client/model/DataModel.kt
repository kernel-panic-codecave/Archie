package net.kernelpanicsoft.archie.client.model

import net.minecraft.client.renderer.RenderType
import net.minecraft.client.renderer.block.model.BakedQuad
import net.minecraft.client.resources.model.BakedModel
import net.minecraft.core.Direction
import net.minecraft.util.RandomSource
import net.minecraft.world.level.block.state.BlockState

/**
 * A block model that changes with the block entity's contents. The block entity implements [ModelDataSource] to
 * provide the data. Add the model with [ModelBakeEvents].
 *
 * It's also used where there's no block entity, such as for the item. It then gets no data.
 *
 * @param T the data from the block entity
 * @param dataType [T]'s class. Data of any other type is treated as `null`.
 */
abstract class DataModel<T : Any>(private val dataType: Class<T>) : BakedModel {
	/**
	 * The quads to draw.
	 *
	 * @param state the block's state, or `null` for an item
	 * @param side the side whose quads to get, or `null` for those that are never culled
	 * @param data what [ModelDataSource.modelData] returned, or `null` if there's none
	 * @param renderType the layer being built, or `null` for every layer
	 */
	abstract fun quads(state: BlockState?, side: Direction?, random: RandomSource, data: T?, renderType: RenderType?): List<BakedQuad>

	/** The layers this model draws in. Only solid by default. */
	open fun renderTypes(state: BlockState, random: RandomSource, data: T?): List<RenderType> = listOf(RenderType.solid())

	final override fun getQuads(state: BlockState?, side: Direction?, random: RandomSource): List<BakedQuad> =
		quads(state, side, random, null, null)

	/** [data] as a [T], or `null` if it's something else. */
	fun dataOf(data: Any?): T? = if (dataType.isInstance(data)) dataType.cast(data) else null

	/** This model wrapped for the current loader. */
	internal fun adapted(): BakedModel = ArchieModels.adapt(this)
}

/** A block entity whose block is drawn by a [DataModel]. Call [ArchieModels.refresh] when the data changes. */
interface ModelDataSource<T : Any> {
	/**
	 * What the model should show, or `null` for nothing. Called on the client thread but used on others, so return
	 * something that won't change.
	 */
	fun modelData(): T?
}
