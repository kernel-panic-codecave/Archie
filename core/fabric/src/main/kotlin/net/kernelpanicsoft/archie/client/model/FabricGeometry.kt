package net.kernelpanicsoft.archie.client.model

import com.google.gson.JsonDeserializationContext
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import net.fabricmc.fabric.api.client.model.loading.v1.PreparableModelLoadingPlugin
import net.minecraft.client.renderer.block.model.BlockModel
import net.minecraft.client.renderer.texture.TextureAtlasSprite
import net.minecraft.client.resources.model.BakedModel
import net.minecraft.client.resources.model.Material
import net.minecraft.client.resources.model.ModelBaker
import net.minecraft.client.resources.model.ModelState
import net.minecraft.client.resources.model.UnbakedModel
import net.minecraft.resources.ResourceLocation
import net.minecraft.server.packs.resources.ResourceManager
import org.slf4j.LoggerFactory
import java.lang.reflect.Type
import java.util.concurrent.CompletableFuture
import java.util.concurrent.Executor
import java.util.function.Function

/**
 * [ModelLoaders] on Fabric, which has no `"loader"` key of its own: model files naming a registered
 * loader are found and read before models load, then handed to the game as models through Fabric's
 * model resolver.
 */
object FabricGeometry {
	private val LOGGER = LoggerFactory.getLogger("Archie/ModelLoaders")

	/** Hands every model file naming a registered loader to the game as the model its loader reads. */
	fun register() {
		PreparableModelLoadingPlugin.register(::read) { models, context ->
			context.resolveModel().register { resolving -> models[resolving.id()] }
		}
	}

	/** Every model file in [resources] naming a registered loader, read, by model id. */
	private fun read(resources: ResourceManager, executor: Executor): CompletableFuture<Map<ResourceLocation, UnbakedModel>> =
		CompletableFuture.supplyAsync({
			val loaders = ModelLoaders.registered
			if (loaders.isEmpty()) return@supplyAsync emptyMap()
			val models = HashMap<ResourceLocation, UnbakedModel>()
			for ((file, resource) in resources.listResources("models") { it.path.endsWith(".json") }) {
				val text = resource.openAsReader().use { it.readText() }
				val json = runCatching { JsonParser.parseString(text).asJsonObject }.getOrNull() ?: continue
				val loaderId = json.get("loader")?.takeIf { it.isJsonPrimitive }?.asString?.let(ResourceLocation::tryParse) ?: continue
				val loader = loaders[loaderId] ?: continue
				val id = file.withPath(file.path.removePrefix("models/").removeSuffix(".json"))
				runCatching { models[id] = Model(loader.read(json, CONTEXT), BlockModel.fromString(text)) }
					.onFailure { LOGGER.error("Couldn't read model {} with loader {}", id, loaderId, it) }
			}
			models
		}, executor)

	/** Deserializes the parts of a vanilla model file, as the game's own model reader does. */
	private val CONTEXT = object : JsonDeserializationContext {
		override fun <T> deserialize(json: JsonElement, typeOfT: Type): T = BlockModel.GSON.fromJson(json, typeOfT)
	}

	/** A [Geometry] as a vanilla model, its textures and parent read from the same file. */
	private class Model(private val geometry: Geometry, private val file: BlockModel) : UnbakedModel {
		override fun getDependencies(): Collection<ResourceLocation> = geometry.dependencies() + file.dependencies

		override fun resolveParents(resolver: Function<ResourceLocation, UnbakedModel>) {
			file.resolveParents(resolver)
			for (dependency in geometry.dependencies()) resolver.apply(dependency).resolveParents(resolver)
		}

		override fun bake(baker: ModelBaker, sprites: Function<Material, TextureAtlasSprite>, modelState: ModelState): BakedModel =
			geometry.bake(object : GeometryContext {
				override val state: ModelState = modelState
				override fun material(name: String): Material = file.getMaterial(name)
				override fun sprite(material: Material): TextureAtlasSprite = sprites.apply(material)
				override fun bake(id: ResourceLocation): BakedModel? = baker.bake(id, modelState)
			})
	}
}
