package net.kernelpanicsoft.archie.client.model

import net.minecraft.client.renderer.texture.TextureAtlasSprite
import net.minecraft.client.resources.model.BakedModel
import net.minecraft.client.resources.model.Material
import net.minecraft.client.resources.model.ModelResourceLocation
import org.jetbrains.annotations.ApiStatus
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Lets you add or replace models from code, each time resources are reloaded. Handlers run in the order they
 * were registered, after models are baked and before they're assigned to block states. They can use a
 * [DataModel] for any of them.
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
	 * Runs the handlers on [models] and wraps every [DataModel] for the current loader.
	 *
	 * @param sprites looks up a texture's sprite
	 */
	@ApiStatus.Internal
	fun bake(models: MutableMap<ModelResourceLocation, BakedModel>, sprites: (Material) -> TextureAtlasSprite) {
		val context = BakeContext(models, sprites)
		for (handler in handlers) handler(context)
		for (entry in models.entries) {
			val model = entry.value as? DataModel<*> ?: continue
			entry.setValue(model.adapted())
		}
	}
}
