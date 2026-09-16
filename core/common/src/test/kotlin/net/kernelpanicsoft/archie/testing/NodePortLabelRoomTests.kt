package net.kernelpanicsoft.archie.testing

import net.kernelpanicsoft.archie.gui.composables.containers.resolveNodeLabelHeight
import net.kernelpanicsoft.archie.gui.composables.containers.resolveNodeLabelRoom
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.math.roundToInt

/**
 * A node is sized so that its own nodule labels fit beside what it draws, rather than on top of it.
 *
 * The assertions restate the geometry the drawing actually uses - a label starts `radius + gap` from
 * the nodule and runs `width × scale`, and nodules divide an edge into one more part than there are
 * of them - so a change to either side that drifts from the other fails here rather than in a
 * screenshot.
 */
class NodePortLabelRoomTests {

    private companion object {
        const val GAP = 2
        const val LINE_HEIGHT = 9
        const val SCALE = 0.5f
    }

    /** Where a label ends, measured inward from the node's own edge, in screen pixels. */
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

    /**
     * The nodule's own radius is drawn at the canvas's scale, not the label's, so it cannot be
     * folded into the scaled width - room that ignored it would be short by exactly one radius.
     */
    @Test
    fun testRoomCountsTheNoduleAtCanvasScale() {
        val near = resolveNodeLabelRoom(40, portRadius = 1, labelScale = SCALE)
        val far = resolveNodeLabelRoom(40, portRadius = 5, labelScale = SCALE)
        assertEquals(8, far - near) { "Four more pixels of radius on each side is eight of width" }
    }

    /** Both sides are served, because the frame centres what it holds. */
    @Test
    fun testRoomIsLeftOnBothSides() {
        assertEquals(2 * (2 + GAP + (30 * SCALE)).roundToInt(), resolveNodeLabelRoom(30, 2, SCALE))
    }

    /** A node whose ports have no names at all is left exactly as it was. */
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

    /** Zoomed out, a label shrinks with the canvas, and so must the room kept for it. */
    @Test
    fun testRoomFollowsTheCanvasZoom() {
        val zoomedOut = resolveNodeLabelRoom(40, portRadius = 1, labelScale = 0.25f)
        val zoomedIn = resolveNodeLabelRoom(40, portRadius = 4, labelScale = 1f)
        assertTrue(zoomedOut < zoomedIn) { "Room must scale with the label it is holding" }
    }
}
