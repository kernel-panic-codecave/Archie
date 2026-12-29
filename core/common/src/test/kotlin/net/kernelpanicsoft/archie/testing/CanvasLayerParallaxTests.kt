package net.kernelpanicsoft.archie.testing

import net.kernelpanicsoft.archie.gui.composables.containers.CanvasLayer
import net.kernelpanicsoft.archie.gui.composables.containers.ParallaxStyle
import net.kernelpanicsoft.archie.gui.composables.containers.resolveLayerOffset
import net.minecraft.resources.ResourceLocation
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * Tests how a rotated background layer moves when the canvas is panned, see [ParallaxStyle]. The offset is applied to the
 * texture before it's rotated, so each style has to handle the angle in its own way.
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

	/** At a quarter turn, panning sideways moves the texture along its other axis. */
	@Test
    fun testAnOrthogonalLayerTurnsItsPanToMatchItsSampling() {
		val offset = resolveLayerOffset(layer(90f, ParallaxStyle.ORTHOGONAL), panX = 100, panY = 0, seconds = 0.0)
		// -100 along x becomes -100 along y.
		assertEquals(0f, offset[0]) { "Expected a quarter turn to leave nothing on the first axis" }
		assertEquals(900f, offset[1]) { "Expected the pan to land on the second axis, wrapped into the tile" }
	}

	/** A relative layer keeps the pan on the same axis of the texture. */
	@Test
	fun testARelativeLayerLeavesItsPanAlone() {
		val offset = resolveLayerOffset(layer(90f, ParallaxStyle.RELATIVE), panX = 100, panY = 0, seconds = 0.0)
		assertEquals(900f, offset[0]) { "Expected the pan to stay on the axis it was made on" }
		assertEquals(0f, offset[1]) { "Expected nothing on the other axis" }
	}

	/** Without rotation, both styles do the same. */
	@Test
	fun testTheStylesAgreeOnAnUnturnedLayer() {
		val relative = resolveLayerOffset(layer(0f, ParallaxStyle.RELATIVE), 37, -19, 0.0)
		val orthogonal = resolveLayerOffset(layer(0f, ParallaxStyle.ORTHOGONAL), 37, -19, 0.0)
		assertEquals(relative[0], orthogonal[0])
		assertEquals(relative[1], orthogonal[1])
	}

	/** A layer drifts along the texture's own axes in either style. */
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

	/** The texture repeats, so an offset is always within one tile. */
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
