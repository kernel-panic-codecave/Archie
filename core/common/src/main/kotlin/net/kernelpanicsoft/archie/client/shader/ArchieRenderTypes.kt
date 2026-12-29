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

		/** Blended by its alpha. */
		TRANSLUCENT({ RenderStateShard.TRANSLUCENT_TRANSPARENCY }),

		/** Added to what's behind it, for a glow. */
		ADDITIVE({ RenderStateShard.ADDITIVE_TRANSPARENCY }),

		/** Added to what's behind it, by its alpha. Used for lightning. */
		LIGHTNING({ RenderStateShard.LIGHTNING_TRANSPARENCY }),
	}

	/**
	 * Creates a render type that draws with [shader].
	 *
	 * @param name a unique name, usually `<mod id>_<what>`
	 * @param cull whether to skip faces pointing away from the camera
	 * @param writeDepth whether it hides things drawn behind it later. Usually off for translucent things.
	 * @param depthTested whether nearer things hide it
	 * @param lightmap whether the world's light affects it
	 * @param viewOffset pulls it slightly towards the camera, to stop it flickering on a surface
	 * @param lines whether it draws lines, with the game's line width
	 * @param bufferSize how many bytes to collect before drawing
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
