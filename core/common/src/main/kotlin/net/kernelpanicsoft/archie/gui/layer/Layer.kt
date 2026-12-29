package net.kernelpanicsoft.archie.gui.layer

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Composition
import androidx.compose.runtime.CompositionContext
import net.kernelpanicsoft.archie.gui.layout.LayoutNode
import net.kernelpanicsoft.archie.gui.nodes.LayoutNodeApplier
import java.util.*

/**
 * A layer of a screen, such as a modal or a tooltip, with a node tree and composition of its own. Opened and closed by
 * [LayerStackManager].
 *
 * @property id identifies the layer, for removing it
 * @property rootNode the root of its node tree
 * @property composition its composition
 */
class Layer(
    val id: UUID = UUID.randomUUID(),
    depth: Int,
    parentComposition: CompositionContext,
    content: @Composable () -> Unit,
) {
    val rootNode = LayoutNode("Root").apply { layer = depth }

    private var cachedRootContainer: LayoutNode? = null

    /**
     * The layer's `RootContainer` node, if there is one.
     *
     * Looked up again if the last one is no longer part of the tree, since recomposition can replace it. A removed node
     * keeps its old position, and the screen would be placed by that.
     */
    val rootContainerNode: LayoutNode?
        get() {
            cachedRootContainer?.let { if (it.isAttachedTo(rootNode)) return it }
            return rootNode.findNode("RootContainer").also { cachedRootContainer = it }
        }

    /** Finds a descendant of [rootNode] by name. See [LayoutNode.findNode]. */
    fun findNode(name: String): LayoutNode? = rootNode.findNode(name)



    val composition = Composition(LayoutNodeApplier(rootNode), parentComposition)

    init {
        composition.setContent(content)
    }

    /** Disposes the composition. [LayerStackManager.pop] and [LayerStackManager.popById] do this. */
    fun dispose() = composition.dispose()
}
