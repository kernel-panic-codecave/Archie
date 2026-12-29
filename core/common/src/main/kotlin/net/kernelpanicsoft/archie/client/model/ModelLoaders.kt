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
 * Lets your own code read model files. A file with the loader's id as its `"loader"` is passed to it, and the
 * same file works on both loaders. Register loaders when your mod is constructed, before resources are loaded.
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

/** Reads a model file into a [Geometry], see [ModelLoaders]. */
fun interface GeometryLoader {
	/**
	 * Reads a model file.
	 *
	 * @param json the whole file
	 * @param context reads the parts that work as in Minecraft's models, such as elements and transforms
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

	/** The texture called [name] in the file's `"textures"` or a parent's. */
	fun material(name: String): Material

	/** [material]'s sprite in its stitched atlas. */
	fun sprite(material: Material): TextureAtlasSprite

	/** The model [id] baked with this one's [state], or `null` where it cannot be. */
	fun bake(id: ResourceLocation): BakedModel?
}
