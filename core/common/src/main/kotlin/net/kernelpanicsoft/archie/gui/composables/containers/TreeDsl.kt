package net.kernelpanicsoft.archie.gui.composables.containers

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import net.kernelpanicsoft.archie.gui.modifiers.Modifier
import net.minecraft.resources.ResourceLocation

/** Keeps the functions of an outer node from being called inside a nested one. */
@DslMarker
annotation class TreeDsl

/** A node of a [tree]. Changing [data], [children] or [parents] updates any [NodeTreeView] showing it. */
@TreeDsl
class TreeNode<K : Any, V> internal constructor(val id: K, initialData: V) {
    var data: V by mutableStateOf(initialData)
    val children: MutableList<TreeNode<K, V>> = mutableStateListOf()
    val parents: MutableList<TreeNode<K, V>> = mutableStateListOf()
}

/**
 * Collects the settings of a node, and turns them into its data. Extend it with the properties you want to set in
 * `node(id) { }`.
 *
 * @param K the type of the ids
 * @param V the type of the data
 * @param Self the class extending this
 */
@TreeDsl
abstract class NodeBuilder<K : Any, V, Self : NodeBuilder<K, V, Self>>(val id: K) {
    private val childrenBlocks = mutableListOf<TreeScope<K, V, Self>.() -> Unit>()
    internal val dependsOnNodes = mutableListOf<TreeNode<K, V>>()
    internal val dependsOnIds = mutableListOf<K>()

    /** Creates the node's data. */
    abstract fun build(): V

    /** Declares nodes below this one. Can be called several times. */
    fun children(block: TreeScope<K, V, Self>.() -> Unit) {
        childrenBlocks += block
    }

    /** Adds [node] as an extra prerequisite of this node. */
    fun dependsOn(node: TreeNode<K, V>) {
        dependsOnNodes += node
    }

    /** Adds another parent, by its [id]. It can be declared anywhere in the same [tree]. */
    fun dependsOn(id: K) {
        dependsOnIds += id
    }

    /** Runs every [children] block against [node]/[registry]. */
    internal fun runChildren(node: TreeNode<K, V>, registry: TreeRegistry<K, V, Self>) {
        for (block in childrenBlocks) TreeScope(node, registry).block()
    }
}

/** The nodes made by [tree]. Get one by its id, or start from the [roots]. */
class TreeRegistry<K : Any, V, B : NodeBuilder<K, V, B>> internal constructor(internal val factory: (K) -> B) {
    private val byId: MutableMap<K, TreeNode<K, V>> = mutableStateMapOf()
    private val mutableRoots: MutableList<TreeNode<K, V>> = mutableStateListOf()
    internal val pendingEdges = mutableListOf<Pair<TreeNode<K, V>, K>>()

    /** Every top-level [TreeScope.node] call in the [tree] that built this registry. */
    val roots: List<TreeNode<K, V>> get() = mutableRoots

    /** The node registered under [id], or `null` if none was. */
    operator fun get(id: K): TreeNode<K, V>? = byId[id]

    /** Every [TreeNode] this registry holds, [roots] and descendants alike. */
    internal fun allNodes(): Collection<TreeNode<K, V>> = byId.values

    internal fun register(id: K, data: V): TreeNode<K, V> {
        require(id !in byId) { "Duplicate tree node id: $id" }
        val node = TreeNode(id, data)
        byId[id] = node
        return node
    }

    internal fun addRoot(node: TreeNode<K, V>) {
        mutableRoots += node
    }

    /** Resolves every [pendingEdges] entry once the whole builder has run. */
    internal fun resolvePendingEdges() {
        for ((child, parentId) in pendingEdges) {
            val parent = requireNotNull(byId[parentId]) { "dependsOn(\"$parentId\") on node \"${child.id}\" names an id this tree() never declared a node for" }
            if (parent !== child && parent !in child.parents) child.parents += parent
        }
    }
}

/** Declares nodes, at the top of a [tree] or below another node. */
@TreeDsl
class TreeScope<K : Any, V, B : NodeBuilder<K, V, B>> internal constructor(private val owner: TreeNode<K, V>?, private val registry: TreeRegistry<K, V, B>) {
    /**
     * Declares a node.
     *
     * @param id identifies the node, for [NodeBuilder.dependsOn] and [TreeRegistry.get]
     * @param configure sets the node's properties and children
     */
    fun node(id: K, configure: B.() -> Unit = {}): TreeNode<K, V> {
        val builder = registry.factory(id)
        builder.configure()
        val data = builder.build()
        val node = registry.register(id, data)
        owner?.children?.add(node)
        for (parent in builder.dependsOnNodes) if (parent !== node && parent !in node.parents) node.parents += parent
        for (parentId in builder.dependsOnIds) registry.pendingEdges += node to parentId
        builder.runChildren(node, registry)
        if (owner == null)
            registry.addRoot(node)
        else
            node.parents += owner
        return node
    }
}

/**
 * Builds a tree of nodes to show in a [NodeTreeView]. It can have several roots, and nodes with several parents.
 * ```kotlin
 * class SkillBuilder(id: String) : NodeBuilder<String, Skill, SkillBuilder>(id) {
 *     var label = ""
 *     var locked = false
 *     override fun build() = Skill(label, locked)
 * }
 *
 * val skills = tree(::SkillBuilder) {
 *     node("gathering") {
 *         label = "Gathering"
 *         children {
 *             node("mining") { label = "Mining" }
 *             node("fishing") { label = "Fishing"; locked = true }
 *             node("trading") { label = "Trading"; dependsOn("mining") }
 *         }
 *     }
 * }
 * ```
 *
 * @param factory creates the builder of a node, given its id
 * @param block declares the roots
 */
fun <K : Any, V, B : NodeBuilder<K, V, B>> tree(factory: (K) -> B, block: TreeScope<K, V, B>.() -> Unit): TreeRegistry<K, V, B> {
    val registry = TreeRegistry(factory)
    TreeScope(null, registry).block()
    registry.resolvePendingEdges()
    return registry
}

/** A [tree] that is built once and remembered. */
@Composable
fun <K : Any, V, B : NodeBuilder<K, V, B>> rememberTree(factory: (K) -> B, block: TreeScope<K, V, B>.() -> Unit): TreeRegistry<K, V, B> =
    remember { tree(factory, block) }

/**
 * A [NodeTreeView] for nodes made with [tree]. Its other parameters are those of the general one.
 *
 * @param roots the tree
 * @param visible whether a node is shown
 */
@Composable
fun <K : Any, V, B : NodeBuilder<K, V, B>> NodeTreeView(
    roots: TreeRegistry<K, V, B>,
    modifier: Modifier = Modifier,
    columnGap: Int = 26,
    rowGap: Int = 6,
    connectorStyle: (TreeNode<K, V>) -> ConnectorStyle = { ConnectorStyle.SOLID },
    connectorColor: (TreeNode<K, V>) -> Int = { 0xFF808080.toInt() },
    connectorThickness: (TreeNode<K, V>) -> Int = { 1 },
    connectorAnimation: (TreeNode<K, V>) -> ConnectorAnimation = { ConnectorAnimation.NONE },
    connectorShape: (TreeNode<K, V>) -> ConnectorShape = { ConnectorShape.ELBOW },
    connectorDirection: (TreeNode<K, V>) -> ConnectorDirection = { ConnectorDirection.CHILD_TO_PARENT },
    nodeAnimation: (TreeNode<K, V>) -> NodeAnimation = { NodeAnimation.NONE },
    rootAlignment: RootAlignment = RootAlignment.START,
    visible: (TreeNode<K, V>) -> Boolean = { true },
    onVisibilityChanged: (TreeNode<K, V>, Boolean) -> Unit = { _, _ -> },
    state: PannableCanvasState = rememberPannableCanvasState(),
	backgroundLayers: List<CanvasLayer> = emptyList(),
    panelTexture: String = "surface",
    panelVariant: String? = "inset_transparent",
    panelContentPadding: Int = 5,
    content: @Composable (TreeNode<K, V>) -> Unit,
) = NodeTreeView<TreeNode<K, V>>(
    roots = roots.roots,
    children = { it.children },
    parents = { it.parents },
    modifier = modifier,
    columnGap = columnGap,
    rowGap = rowGap,
    connectorStyle = connectorStyle,
    connectorColor = connectorColor,
    connectorThickness = connectorThickness,
    connectorAnimation = connectorAnimation,
    connectorShape = connectorShape,
    connectorDirection = connectorDirection,
    nodeAnimation = nodeAnimation,
    rootAlignment = rootAlignment,
    dedupe = true,
    key = { it.id },
    visible = visible,
    onVisibilityChanged = { node, isVisible -> onVisibilityChanged(node, isVisible) },
    state = state,
		backgroundLayers = backgroundLayers,
    panelTexture = panelTexture,
    panelVariant = panelVariant,
    panelContentPadding = panelContentPadding,
    content = content,
)
