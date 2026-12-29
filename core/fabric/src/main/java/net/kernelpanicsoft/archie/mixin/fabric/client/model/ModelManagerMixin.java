package net.kernelpanicsoft.archie.mixin.fabric.client.model;

import net.kernelpanicsoft.archie.client.model.ModelBakeEvents;
import net.minecraft.client.resources.model.AtlasSet;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.ModelBakery;
import net.minecraft.client.resources.model.ModelManager;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.profiling.ProfilerFiller;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Map;

/**
 * Runs {@link ModelBakeEvents} after the models are baked and before block states use them, when NeoForge fires
 * {@code ModelEvent.ModifyBakingResult}.
 */
@Mixin(ModelManager.class)
public abstract class ModelManagerMixin {
	@Inject(
		method = "loadModels",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/client/resources/model/ModelBakery;getBakedTopLevelModels()Ljava/util/Map;", ordinal = 0)
	)
	private void archie$bake(ProfilerFiller profiler, Map<ResourceLocation, AtlasSet.StitchResult> atlases, ModelBakery bakery, CallbackInfoReturnable<?> cir) {
		ModelBakeEvents.INSTANCE.bake(bakery.getBakedTopLevelModels(), material -> {
			AtlasSet.StitchResult atlas = atlases.get(material.atlasLocation());
			TextureAtlasSprite sprite = atlas.getSprite(material.texture());
			return sprite != null ? sprite : atlas.missing();
		});
	}
}
