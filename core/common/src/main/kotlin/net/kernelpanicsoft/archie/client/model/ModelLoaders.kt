package net.kernelpanicsoft.archie.client.model

import com.google.gson.JsonDeserializationContext
import com.google.gson.JsonObject
import net.minecraft.client.renderer.texture.TextureAtlasSprite
import net.minecraft.client.resources.model.BakedModel
import net.minecraft.client.resources.model.Material
import net.minecraft.client.resources.model.ModelState
import net.minecraft.resources.ResourceLocation
import org.jetbrains.annotations.ApiStatus
import java.util.concurrent.ConcurrentHashMap

/**
 * Model JSON baked by your own code: a model file naming one of these loaders in its `"loader"` key
 * is read by it into a [Geometry], which bakes the model - on both loaders, from the same JSON.
 *
 * Register while your mod is being constructed, before the client's first resource load.
 */
object ModelLoaders {
	private val loaders = ConcurrentHashMap<ResourceLocation, GeometryLoader>()

	/** Every loader registered, by the id a model's `"loader"` key names it with. */
	@get:ApiStatus.Internal
	val registered: Map<ResourceLocation, GeometryLoader> get() = loaders

	/** Has model files whose `"loader"` is [id] read by [loader]. */
	fun register(id: ResourceLocation, loader: GeometryLoader) {
		loaders[id] = loader
	}
}

/** Reads a model file into the [Geometry] that bakes it - see [ModelLoaders]. */
fun interface GeometryLoader {
	/**
	 * The geometry [json] describes.
	 *
	 * @param json the whole model file, `"loader"`, `"parent"` and `"textures"` included
	 * @param context deserializes the parts of a vanilla model file - elements, faces, transforms
	 */
	fun read(json: JsonObject, context: JsonDeserializationContext): Geometry
}

/** A model read by a [GeometryLoader], baked when the game bakes its models. */
interface Geometry {
	/** Other models this one bakes from, loaded before it is baked. */
	fun dependencies(): Collection<ResourceLocation> = emptyList()

	/** This model, baked. */
	fun bake(context: GeometryContext): BakedModel
}

/** What a [Geometry] bakes with. */
interface GeometryContext {
	/** How the model is turned for the block state it is baked for. */
	val state: ModelState

	/**
	 * The texture the model file's `"textures"` names [name] - looked up through its parents, as a
	 * vanilla model's are.
	 */
	fun material(name: String): Material

	/** [material]'s sprite in its stitched atlas. */
	fun sprite(material: Material): TextureAtlasSprite

	/** The model [id] baked with this one's [state], or `null` where it cannot be. */
	fun bake(id: ResourceLocation): BakedModel?
}
