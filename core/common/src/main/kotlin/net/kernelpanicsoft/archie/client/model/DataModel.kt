package net.kernelpanicsoft.archie.client.model

import net.minecraft.client.renderer.RenderType
import net.minecraft.client.renderer.block.model.BakedQuad
import net.minecraft.client.resources.model.BakedModel
import net.minecraft.core.Direction
import net.minecraft.util.RandomSource
import net.minecraft.world.level.block.state.BlockState

/**
 * A baked model whose quads depend on its block entity: the block entity, a [ModelDataSource],
 * hands over a snapshot of what it shows, and the model draws from that.
 *
 * Put one in the bake result through [ModelBakeEvents]; Archie puts it behind its loader's own
 * adapter, which fetches the data where the chunk is built - NeoForge's model data, Fabric's render
 * data. A model asked through vanilla's own [getQuads] - as an item, or by something unaware of
 * either - is asked with no data and for every render type.
 *
 * @param T what the block entity hands over
 * @param dataType [T]'s class, which data handed over is checked against: anything else reaches the
 *   model as `null`
 */
abstract class DataModel<T : Any>(private val dataType: Class<T>) : BakedModel {
	/**
	 * The quads to draw.
	 *
	 * @param state the block state drawn, or `null` for an item
	 * @param side the face whose culled quads are asked for, or `null` for the quads never culled
	 * @param data what the block entity's [ModelDataSource.modelData] answered, or `null` where there
	 *   is no block entity, it gave nothing, or it gave something other than a [T]
	 * @param renderType the chunk layer being built, or `null` for every layer at once
	 */
	abstract fun quads(state: BlockState?, side: Direction?, random: RandomSource, data: T?, renderType: RenderType?): List<BakedQuad>

	/** The chunk layers [quads] has anything for with [data] - solid alone unless overridden. */
	open fun renderTypes(state: BlockState, random: RandomSource, data: T?): List<RenderType> = listOf(RenderType.solid())

	final override fun getQuads(state: BlockState?, side: Direction?, random: RandomSource): List<BakedQuad> =
		quads(state, side, random, null, null)

	/** [data] as a [T], or `null` where it is anything else - how a loader's adapter hands data over. */
	fun dataOf(data: Any?): T? = if (dataType.isInstance(data)) dataType.cast(data) else null

	/** This model behind the running loader's adapter - see [ArchieModels.adapt]. */
	internal fun adapted(): BakedModel = ArchieModels.adapt(this)
}

/**
 * A block entity whose block is drawn by a [DataModel], handing it what to draw - a [T], which the
 * model takes as its own data type.
 *
 * Asked on the client's own thread while a chunk is being prepared for building, never from the
 * threads that build it; the answer is handed to the model as it is, so it should be an immutable
 * snapshot. Call [ArchieModels.refresh] when it would answer differently.
 */
interface ModelDataSource<T : Any> {
	/** What this block's model draws from now, or `null` for nothing. */
	fun modelData(): T?
}
