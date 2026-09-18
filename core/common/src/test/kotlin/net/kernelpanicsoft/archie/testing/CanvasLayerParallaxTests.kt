package net.kernelpanicsoft.archie.testing

import net.kernelpanicsoft.archie.gui.composables.containers.CanvasLayer
import net.kernelpanicsoft.archie.gui.composables.containers.ParallaxStyle
import net.kernelpanicsoft.archie.gui.composables.containers.resolveLayerOffset
import net.minecraft.resources.ResourceLocation
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * How a turned backdrop layer moves when the canvas is panned - see [ParallaxStyle].
 *
 * The offset is applied in the texture's own space while what is drawn through it has already been
 * turned, so the two interact. These pin which way round that goes for each style, because the
 * difference is invisible in the code and obvious only on screen.
 */
class CanvasLayerParallaxTests {

	private val texture = ResourceLocation.fromNamespaceAndPath("archie", "test")

	private fun layer(rotation: Float, style: ParallaxStyle) = CanvasLayer(
		texture = texture,
		tileSize = 1000,
		rotation = rotation,
		parallaxStyle = style,
		parallax = 1f,
	)

	/** A quarter turn sends a sideways pan straight down the other axis. */
	@Test
    fun testAnOrthogonalLayerTurnsItsPanToMatchItsSampling() {
		val offset = resolveLayerOffset(layer(90f, ParallaxStyle.ORTHOGONAL), panX = 100, panY = 0, seconds = 0.0)
		// -100 along x, turned a quarter clockwise, is -100 along y and nothing along x.
		assertEquals(0f, offset[0]) { "Expected a quarter turn to leave nothing on the first axis" }
		assertEquals(900f, offset[1]) { "Expected the pan to land on the second axis, wrapped into the tile" }
	}

	/** The same layer left relative keeps the pan on the axis it was made on. */
	@Test
	fun testARelativeLayerLeavesItsPanAlone() {
		val offset = resolveLayerOffset(layer(90f, ParallaxStyle.RELATIVE), panX = 100, panY = 0, seconds = 0.0)
		assertEquals(900f, offset[0]) { "Expected the pan to stay on the axis it was made on" }
		assertEquals(0f, offset[1]) { "Expected nothing on the other axis" }
	}

	/** With nothing turned, the two styles cannot differ. */
	@Test
	fun testTheStylesAgreeOnAnUnturnedLayer() {
		val relative = resolveLayerOffset(layer(0f, ParallaxStyle.RELATIVE), 37, -19, 0.0)
		val orthogonal = resolveLayerOffset(layer(0f, ParallaxStyle.ORTHOGONAL), 37, -19, 0.0)
		assertEquals(relative[0], orthogonal[0])
		assertEquals(relative[1], orthogonal[1])
	}

	/**
	 * A drift is the layer's own movement and keeps the layer's own axes, whatever the style.
	 *
	 * The counterpart to [testAnOrthogonalLayerTurnsItsPanToMatchItsSampling]: an orthogonal layer
	 * answers the *viewer* squarely, while a starfield still rises the way it is angled.
	 */
	@Test
	fun testDriftKeepsItsOwnAngleWhateverTheStyle() {
		for (style in ParallaxStyle.entries) {
			val drifting = CanvasLayer(
				texture = texture,
				tileSize = 1000,
				rotation = 90f,
				parallaxStyle = style,
				parallax = 0f,
				driftX = 10f,
			)
			val offset = resolveLayerOffset(drifting, panX = 0, panY = 0, seconds = 10.0)
			assertEquals(900f, offset[0]) { "Expected the drift to stay on its own axis under $style" }
			assertEquals(0f, offset[1]) { "Expected nothing on the other axis under $style" }
		}
	}

	/** Whatever the angle, an offset stays inside one tile - the sampling wraps and so must this. */
	@Test
	fun testAnOffsetAlwaysLandsInsideOneTile() {
		for (rotation in intArrayOf(0, 17, 90, 180, 271, 8642)) {
			for (style in ParallaxStyle.entries) {
				val offset = resolveLayerOffset(layer(rotation.toFloat(), style), -4321, 9876, 12.5)
				assertTrue(offset[0] >= 0f && offset[0] < 1000f) { "u out of tile at $rotation/$style: ${offset[0]}" }
				assertTrue(offset[1] >= 0f && offset[1] < 1000f) { "v out of tile at $rotation/$style: ${offset[1]}" }
			}
		}
	}
}
