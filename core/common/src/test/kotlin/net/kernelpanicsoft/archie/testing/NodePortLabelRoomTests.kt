package net.kernelpanicsoft.archie.testing

import net.kernelpanicsoft.archie.gui.composables.containers.resolveNodeLabelHeight
import net.kernelpanicsoft.archie.gui.composables.containers.resolveNodeLabelRoom
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.math.roundToInt

/**
 * Tests that a node leaves enough room for the labels of its ports beside its content. A label starts `radius + gap` from
 * the port and is `width * scale` wide, the same as when it's drawn.
 */
class NodePortLabelRoomTests {

    private companion object {
        const val GAP = 2
        const val LINE_HEIGHT = 9
        const val SCALE = 0.5f
    }

    /** How far a label reaches into the node, in pixels. */
    private fun labelReach(labelWidth: Int, radius: Int, scale: Float) = radius + GAP + labelWidth * scale

    @Test
    fun testRoomHoldsTheLabelItWasMeasuredFor() {
        for (labelWidth in intArrayOf(6, 20, 37, 64, 120)) {
            for (radius in 1..4) {
                val room = resolveNodeLabelRoom(labelWidth, radius, SCALE)
                assertTrue(room / 2f >= labelReach(labelWidth, radius, SCALE) - 0.5f) {
                    "A $labelWidth-wide label beside a $radius nodule reaches " +
                        "${labelReach(labelWidth, radius, SCALE)} but was given ${room / 2f} a side"
                }
            }
        }
    }

    /** The port has the scale of the canvas, and not that of the label. */
    @Test
    fun testRoomCountsTheNoduleAtCanvasScale() {
        val near = resolveNodeLabelRoom(40, portRadius = 1, labelScale = SCALE)
        val far = resolveNodeLabelRoom(40, portRadius = 5, labelScale = SCALE)
        assertEquals(8, far - near) { "Four more pixels of radius on each side is eight of width" }
    }

    /** There's the same room on both sides, as the content is centred. */
    @Test
    fun testRoomIsLeftOnBothSides() {
        assertEquals(2 * (2 + GAP + (30 * SCALE)).roundToInt(), resolveNodeLabelRoom(30, 2, SCALE))
    }

    /** Without labels, the node's size doesn't change. */
    @Test
    fun testUnnamedPortsAskForNothing() {
        assertEquals(0, resolveNodeLabelRoom(0, 2, SCALE))
        assertEquals(0, resolveNodeLabelHeight(0, LINE_HEIGHT, SCALE))
    }

    @Test
    fun testHeightKeepsTwoLabelsOnOneEdgeApart() {
        for (ports in 1..6) {
            val height = resolveNodeLabelHeight(ports, LINE_HEIGHT, SCALE)
            val spacing = height / (ports + 1f)
            assertTrue(spacing >= LINE_HEIGHT * SCALE) {
                "$ports nodules in ${height}px leaves ${spacing}px between labels ${LINE_HEIGHT * SCALE}px tall"
            }
        }
    }

    /** Labels get smaller when zooming out, and so does the room for them. */
    @Test
    fun testRoomFollowsTheCanvasZoom() {
        val zoomedOut = resolveNodeLabelRoom(40, portRadius = 1, labelScale = 0.25f)
        val zoomedIn = resolveNodeLabelRoom(40, portRadius = 4, labelScale = 1f)
        assertTrue(zoomedOut < zoomedIn) { "Room must scale with the label it is holding" }
    }
}
