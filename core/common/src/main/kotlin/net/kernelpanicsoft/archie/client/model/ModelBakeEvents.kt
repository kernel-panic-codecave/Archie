package net.kernelpanicsoft.archie.client.model

import net.minecraft.client.renderer.texture.TextureAtlasSprite
import net.minecraft.client.resources.model.BakedModel
import net.minecraft.client.resources.model.Material
import net.minecraft.client.resources.model.ModelResourceLocation
import org.jetbrains.annotations.ApiStatus
import java.util.concurrent.CopyOnWriteArrayList

/**
 * The moment every model has been baked, on both loaders: what a mod hooks to put a model built in
 * code in place of a block's own, or to wrap one that is already there.
 *
 * Runs on every resource reload, once all models are baked and before any block state is matched to
 * one - NeoForge's `ModelEvent.ModifyBakingResult`, and the same point in Fabric's model loading.
 * Handlers run in registration order over one shared [BakeContext]. Once they have all run, every
 * [DataModel] in the result is put behind its loader's adapter, so a model drawing from its block
 * entity's [ModelDataSource] works wherever it ended up.
 */
object ModelBakeEvents {
	private val handlers = CopyOnWriteArrayList<(BakeContext) -> Unit>()

	/**
	 * Adds [handler], run on every reload once every model is baked. Register while your mod is being
	 * constructed, before the client's first resource load.
	 */
	fun register(handler: (BakeContext) -> Unit) {
		handlers += handler
	}

	/**
	 * Runs every handler over [models] - the baked result, keyed as the game looks models up - then
	 * puts each [DataModel] behind its loader's adapter. Called by each loader's own hook.
	 *
	 * @param sprites looks up a texture in its stitched atlas
	 */
	@ApiStatus.Internal
	fun bake(models: MutableMap<ModelResourceLocation, BakedModel>, sprites: (Material) -> TextureAtlasSprite) {
		val context = BakeContext(models, sprites)
		for (handler in handlers) handler(context)
		for (entry in models.entries) {
			val model = entry.value as? DataModel ?: continue
			entry.setValue(ArchieModels.adapt(model))
		}
	}
}
