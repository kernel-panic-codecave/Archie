package net.kernelpanicsoft.archie.testing

import net.kernelpanicsoft.archie.gui.layout.LayoutNode
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * Tests [LayoutNode.isAttachedTo], which tells whether a stored node is still part of the tree. One that was removed is
 * never measured again, so its position would be out of date.
 *
 * As in `LayoutNodeApplier`, adding a node sets its `parent`, and removing it clears that.
 */
class NodeAttachmentTests {

    private fun attach(parent: LayoutNode, child: LayoutNode) {
        parent.children.add(child)
        child.parent = parent
    }

    private fun detach(parent: LayoutNode, child: LayoutNode) {
        parent.children.remove(child)
        child.parent = null
    }

    @Test
    fun testAttachedNodeReportsItsRoot() {
        val root = LayoutNode("Root")
        val container = LayoutNode("RootContainer")
        val leaf = LayoutNode("Slot")
        attach(root, container)
        attach(container, leaf)

        assertTrue(container.isAttachedTo(root)) { "A direct child must report as attached" }
        assertTrue(leaf.isAttachedTo(root)) { "A deeper descendant must report as attached" }
    }

    @Test
    fun testDetachedNodeIsNoLongerAttached() {
        val root = LayoutNode("Root")
        val container = LayoutNode("RootContainer")
        attach(root, container)
        detach(root, container)

        assertFalse(container.isAttachedTo(root)) {
            "A removed node must not report as attached - its geometry is frozen from here on"
        }
    }

    /** Removing a node also detaches everything below it. */
    @Test
    fun testDetachingASubtreeStrandsItsDescendants() {
        val root = LayoutNode("Root")
        val container = LayoutNode("RootContainer")
        val leaf = LayoutNode("Slot")
        attach(root, container)
        attach(container, leaf)
        detach(root, container)

        assertFalse(leaf.isAttachedTo(root)) { "A descendant of a removed node must not report as attached" }
    }

    /** A container that was replaced isn't attached any more. */
    @Test
    fun testAReplacedContainerDoesNotMasqueradeAsCurrent() {
        val root = LayoutNode("Root")
        val original = LayoutNode("RootContainer")
        attach(root, original)
        detach(root, original)
        val replacement = LayoutNode("RootContainer")
        attach(root, replacement)

        assertFalse(original.isAttachedTo(root)) { "The replaced node must be rejected" }
        assertTrue(replacement.isAttachedTo(root)) { "The live node must be accepted" }
        assertTrue(root.findNode("RootContainer") === replacement) {
            "A fresh lookup must find the replacement, not the orphan"
        }
    }
}
