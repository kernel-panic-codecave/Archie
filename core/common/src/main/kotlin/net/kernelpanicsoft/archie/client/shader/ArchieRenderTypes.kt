package net.kernelpanicsoft.archie.client.shader

import com.mojang.blaze3d.vertex.VertexFormat
import net.minecraft.client.renderer.RenderStateShard
import net.minecraft.client.renderer.RenderType
import java.util.OptionalDouble

/**
 * [RenderType]s drawn with a shader from [ArchieShaders], without reaching into the parts of the
 * game that build them, which are not open to mods.
 */
object ArchieRenderTypes {
	/** How what is drawn mixes with what is behind it. */
	enum class Transparency(internal val shard: () -> RenderStateShard.TransparencyStateShard) {
		/** Drawn over, opaque. */
		NONE({ RenderStateShard.NO_TRANSPARENCY }),

		/** Mixed by its own alpha. */
		TRANSLUCENT({ RenderStateShard.TRANSLUCENT_TRANSPARENCY }),

		/** Added on top, so it only ever brightens - a glow. */
		ADDITIVE({ RenderStateShard.ADDITIVE_TRANSPARENCY }),

		/** Added by its own alpha - how lightning and other light-like things are drawn. */
		LIGHTNING({ RenderStateShard.LIGHTNING_TRANSPARENCY }),
	}

	/**
	 * A render type drawing [mode] primitives of [format] with [shader].
	 *
	 * @param name a name unique to this render type, conventionally `<mod id>_<what>`
	 * @param cull whether faces turned away are left out
	 * @param writeDepth whether what is drawn hides what is drawn behind it later; translucent things
	 *   usually leave it off
	 * @param depthTested whether what is drawn is hidden behind what is nearer
	 * @param lightmap whether the world's light is applied
	 * @param viewOffset whether it is pulled a hair toward the camera, so it does not fight a surface
	 *   it lies on
	 * @param lines whether it draws lines, which then take the game's line width
	 * @param bufferSize how many bytes are set aside for it at once before it is drawn early
	 */
	fun create(
		name: String,
		format: VertexFormat,
		mode: VertexFormat.Mode,
		shader: ShaderHandle,
		transparency: Transparency = Transparency.TRANSLUCENT,
		cull: Boolean = true,
		writeDepth: Boolean = true,
		depthTested: Boolean = true,
		lightmap: Boolean = false,
		viewOffset: Boolean = false,
		lines: Boolean = false,
		bufferSize: Int = 1536,
	): RenderType {
		val state = RenderType.CompositeState.builder()
			.setShaderState(RenderStateShard.ShaderStateShard { shader.instance })
			.setTransparencyState(transparency.shard())
			.setCullState(if (cull) RenderStateShard.CULL else RenderStateShard.NO_CULL)
			.setWriteMaskState(if (writeDepth) RenderStateShard.COLOR_DEPTH_WRITE else RenderStateShard.COLOR_WRITE)
			.setDepthTestState(if (depthTested) RenderStateShard.LEQUAL_DEPTH_TEST else RenderStateShard.NO_DEPTH_TEST)
			.setLightmapState(if (lightmap) RenderStateShard.LIGHTMAP else RenderStateShard.NO_LIGHTMAP)
			.setLayeringState(if (viewOffset) RenderStateShard.VIEW_OFFSET_Z_LAYERING else RenderStateShard.NO_LAYERING)
			.setOutputState(if (transparency == Transparency.NONE) RenderStateShard.MAIN_TARGET else RenderStateShard.TRANSLUCENT_TARGET)
		if (lines) state.setLineState(RenderStateShard.LineStateShard(OptionalDouble.empty()))
		return RenderType.create(name, format, mode, bufferSize, state.createCompositeState(false))
	}
}
