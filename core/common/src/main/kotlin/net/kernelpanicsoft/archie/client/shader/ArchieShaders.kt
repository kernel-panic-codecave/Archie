package net.kernelpanicsoft.archie.client.shader

import com.mojang.blaze3d.vertex.VertexFormat
import net.minecraft.client.renderer.ShaderInstance
import net.minecraft.resources.ResourceLocation
import org.jetbrains.annotations.ApiStatus
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Core shaders a mod brings, loaded on both loaders from `assets/<namespace>/shaders/core/<path>.json`
 * and reloaded with the game's own on every resource reload.
 *
 * Register while your mod is being constructed, before the client's first resource load; draw with
 * a shader through [ArchieRenderTypes.create].
 */
object ArchieShaders {
	private val shaders = CopyOnWriteArrayList<ShaderHandle>()

	/** Every shader registered, for each loader's own hook to load. */
	@get:ApiStatus.Internal
	val registered: List<ShaderHandle> get() = shaders

	/** Registers the core shader [id], whose vertices come in [format], and returns its handle. */
	fun register(id: ResourceLocation, format: VertexFormat): ShaderHandle = ShaderHandle(id, format).also { shaders += it }
}

/**
 * One registered core shader.
 *
 * @property id the shader, found at `assets/<namespace>/shaders/core/<path>.json`
 * @property format the vertex format drawn with it
 */
class ShaderHandle internal constructor(val id: ResourceLocation, val format: VertexFormat) {
	/** The shader as last loaded, or `null` before the first resource load has finished. */
	@Volatile
	var instance: ShaderInstance? = null
		@ApiStatus.Internal set
}
