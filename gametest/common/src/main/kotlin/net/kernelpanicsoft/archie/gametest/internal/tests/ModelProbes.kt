package net.kernelpanicsoft.archie.gametest.internal.tests

import com.mojang.blaze3d.vertex.DefaultVertexFormat
import dev.architectury.platform.Platform
import net.kernelpanicsoft.archie.client.model.DataModel
import net.kernelpanicsoft.archie.client.model.Geometry
import net.kernelpanicsoft.archie.client.model.GeometryContext
import net.kernelpanicsoft.archie.client.model.ModelBakeEvents
import net.kernelpanicsoft.archie.client.model.ModelLoaders
import net.kernelpanicsoft.archie.client.shader.ArchieShaders
import net.kernelpanicsoft.archie.client.shader.ShaderHandle
import net.kernelpanicsoft.archie.registries.CustomModelRegistry
import net.minecraft.client.renderer.RenderType
import net.minecraft.client.renderer.block.model.BakedQuad
import net.minecraft.client.renderer.block.model.ItemOverrides
import net.minecraft.client.renderer.block.model.ItemTransforms
import net.minecraft.client.renderer.texture.TextureAtlasSprite
import net.minecraft.client.resources.model.BakedModel
import net.minecraft.core.Direction
import net.minecraft.resources.ResourceLocation
import net.minecraft.util.RandomSource
import net.minecraft.world.level.block.Blocks
import net.minecraft.world.level.block.state.BlockState

/**
 * What [ClientModelGameTest] looks for, registered while archie-gametest is constructed: dirt's
 * model wrapped in a [DataModel] at bake time, a model file read by a loader of its own, and
 * vanilla's `position_color` shader loaded through [ArchieShaders].
 */
internal object ModelProbes {
	/** The loader [LOADED] is read by. */
	val LOADER: ResourceLocation = ResourceLocation.fromNamespaceAndPath("archie_gametest", "probe")

	/** A model file, `assets/archie_gametest/models/probe/loaded.json`, naming [LOADER]. */
	val LOADED: ResourceLocation = ResourceLocation.fromNamespaceAndPath("archie_gametest", "probe/loaded")

	/** How many times models have been baked since the game started. */
	@Volatile
	var bakes = 0

	/** Whether a wrapped dirt model has been asked for its quads. */
	@Volatile
	var asked = false

	/** Vanilla's `position_color` shader, loaded through [ArchieShaders]. */
	lateinit var shader: ShaderHandle

	/**
	 * Registers [LOADER], on every client the gametest mod is installed on: [LOADED] ships in its jar,
	 * and the game reads every model file it finds.
	 */
	fun registerLoader() {
		ModelLoaders.register(LOADER) { _, _ -> Loaded }
	}

	/** Registers the rest, for a gametest run only. */
	fun register() {
		ModelBakeEvents.register { context ->
			bakes++
			context.replace(Blocks.DIRT) { _, model -> model?.let(::Wrapped) ?: error("Dirt has no model") }
		}
		CustomModelRegistry.register(Platform.getMod("archie_gametest"), LOADED)
		shader = ArchieShaders.register(ResourceLocation.withDefaultNamespace("position_color"), DefaultVertexFormat.POSITION_COLOR)
	}

	/** A model drawing exactly what [original] draws, noting that it was asked. */
	class Wrapped(private val original: BakedModel) : DataModel<Any>(Any::class.java) {
		override fun quads(state: BlockState?, side: Direction?, random: RandomSource, data: Any?, renderType: RenderType?): List<BakedQuad> {
			asked = true
			return original.getQuads(state, side, random)
		}

		override fun useAmbientOcclusion(): Boolean = original.useAmbientOcclusion()
		override fun isGui3d(): Boolean = original.isGui3d
		override fun usesBlockLight(): Boolean = original.usesBlockLight()
		override fun isCustomRenderer(): Boolean = original.isCustomRenderer
		override fun getParticleIcon(): TextureAtlasSprite = original.particleIcon
		override fun getTransforms(): ItemTransforms = original.transforms
		override fun getOverrides(): ItemOverrides = original.overrides
	}

	/** The geometry [LOADER] reads every model file into: a model whose particle is the file's own `particle` texture. */
	private object Loaded : Geometry {
		override fun bake(context: GeometryContext): BakedModel = LoadedModel(context.sprite(context.material("particle")))
	}

	/** What [Loaded] bakes - nothing to draw, only a particle to tell it by. */
	class LoadedModel(private val particle: TextureAtlasSprite) : BakedModel {
		override fun getQuads(state: BlockState?, side: Direction?, random: RandomSource): List<BakedQuad> = emptyList()
		override fun useAmbientOcclusion(): Boolean = false
		override fun isGui3d(): Boolean = false
		override fun usesBlockLight(): Boolean = false
		override fun isCustomRenderer(): Boolean = false
		override fun getParticleIcon(): TextureAtlasSprite = particle
		override fun getTransforms(): ItemTransforms = ItemTransforms.NO_TRANSFORMS
		override fun getOverrides(): ItemOverrides = ItemOverrides.EMPTY
	}
}
