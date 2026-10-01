package net.kernelpanicsoft.archie.client.model

import net.minecraft.client.renderer.block.BlockModelShaper
import net.minecraft.client.renderer.texture.TextureAtlasSprite
import net.minecraft.client.resources.model.BakedModel
import net.minecraft.client.resources.model.Material
import net.minecraft.client.resources.model.ModelBakery
import net.minecraft.client.resources.model.ModelResourceLocation
import net.minecraft.resources.ResourceLocation
import net.minecraft.world.inventory.InventoryMenu
import net.minecraft.world.level.block.Block
import net.minecraft.world.level.block.state.BlockState

/**
 * Every baked model of one reload, open to change - what a [ModelBakeEvents] handler is given.
 *
 * @property models the baked result, keyed the way the game looks a model up: a block state's
 *   variant, an item's inventory model, or a standalone model
 */
class BakeContext(
	val models: MutableMap<ModelResourceLocation, BakedModel>,
	private val sprites: (Material) -> TextureAtlasSprite,
) {
	/** The model the game draws where nothing else was found. */
	val missing: BakedModel? get() = models[ModelBakery.MISSING_MODEL_VARIANT]

	/** [material]'s sprite in its stitched atlas, or that atlas's missing sprite. */
	fun sprite(material: Material): TextureAtlasSprite = sprites(material)

	/** [texture]'s sprite in the block atlas - where every texture under `textures/block` and `textures/item` is stitched. */
	fun sprite(texture: ResourceLocation): TextureAtlasSprite = sprite(Material(InventoryMenu.BLOCK_ATLAS, texture))

	/** The baked model at [location], or `null` where none was baked. */
	fun model(location: ModelResourceLocation): BakedModel? = models[location]

	/**
	 * Puts [model]'s answer in place of each of [block]'s state models - given the state and the model
	 * baked for it, or [missing] where the block has no model of its own.
	 */
	fun replace(block: Block, model: (BlockState, BakedModel?) -> BakedModel) {
		for (state in block.stateDefinition.possibleStates) {
			val location = BlockModelShaper.stateToModelLocation(state)
			models[location] = model(state, models[location] ?: missing)
		}
	}

	/** Puts [wrapper]'s answer in place of every baked model whose location passes [predicate]. */
	fun wrap(predicate: (ModelResourceLocation) -> Boolean, wrapper: (ModelResourceLocation, BakedModel) -> BakedModel) {
		for (entry in models.entries) {
			if (predicate(entry.key)) entry.setValue(wrapper(entry.key, entry.value))
		}
	}
}
