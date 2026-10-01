package net.kernelpanicsoft.archie.client.model

import net.minecraft.client.renderer.block.model.ItemOverrides
import net.minecraft.client.renderer.texture.TextureAtlasSprite
import net.minecraft.client.resources.model.BakedModel
import net.minecraft.client.resources.model.Material
import net.minecraft.client.resources.model.ModelBaker
import net.minecraft.client.resources.model.ModelState
import net.minecraft.client.resources.model.UnbakedModel
import net.minecraft.resources.ResourceLocation
import net.neoforged.neoforge.client.model.geometry.IGeometryBakingContext
import net.neoforged.neoforge.client.model.geometry.IGeometryLoader
import net.neoforged.neoforge.client.model.geometry.IUnbakedGeometry
import java.util.function.Function

/** A [Geometry] as NeoForge bakes geometry its model files name a loader for. */
class NeoForgeGeometry(private val geometry: Geometry) : IUnbakedGeometry<NeoForgeGeometry> {
	override fun bake(
		context: IGeometryBakingContext,
		baker: ModelBaker,
		spriteGetter: Function<Material, TextureAtlasSprite>,
		modelState: ModelState,
		overrides: ItemOverrides,
	): BakedModel = geometry.bake(object : GeometryContext {
		override val state: ModelState = modelState
		override fun material(name: String): Material = context.getMaterial(name)
		override fun sprite(material: Material): TextureAtlasSprite = spriteGetter.apply(material)
		override fun bake(id: ResourceLocation): BakedModel? = baker.bake(id, modelState)
	})

	override fun resolveParents(modelGetter: Function<ResourceLocation, UnbakedModel>, context: IGeometryBakingContext) {
		for (dependency in geometry.dependencies()) modelGetter.apply(dependency).resolveParents(modelGetter)
	}

	companion object {
		/** [loader] as a NeoForge geometry loader. */
		fun loaderFor(loader: GeometryLoader): IGeometryLoader<NeoForgeGeometry> =
			IGeometryLoader { json, context -> NeoForgeGeometry(loader.read(json, context)) }
	}
}
