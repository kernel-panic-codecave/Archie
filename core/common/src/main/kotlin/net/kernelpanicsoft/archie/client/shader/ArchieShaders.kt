package net.kernelpanicsoft.archie.client.shader

import com.mojang.blaze3d.vertex.VertexFormat
import net.minecraft.client.renderer.ShaderInstance
import net.minecraft.resources.ResourceLocation
import org.jetbrains.annotations.ApiStatus
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Core shaders from `assets/<namespace>/shaders/core/`, reloaded along with resources. Register them when your
 * mod is constructed, before resources are loaded, and draw with them using [ArchieRenderTypes.create].
 */
object ArchieShaders {
	private val shaders = CopyOnWriteArrayList<ShaderHandle>()

	/** Every registered shader. */
	@get:ApiStatus.Internal
	val registered: List<ShaderHandle> get() = shaders

	/** Registers the core shader [id], whose vertices come in [format], and returns its handle. */
	fun register(id: ResourceLocation, format: VertexFormat): ShaderHandle = ShaderHandle(id, format).also { shaders += it }
}

/**
 * A registered core shader.
 *
 * @property id where it is: `assets/<namespace>/shaders/core/<path>.json`
 * @property format its vertex format
 */
class ShaderHandle internal constructor(val id: ResourceLocation, val format: VertexFormat) {
	/** The shader as last loaded, or `null` before the first resource load has finished. */
	@Volatile
	var instance: ShaderInstance? = null
		@ApiStatus.Internal set
}
