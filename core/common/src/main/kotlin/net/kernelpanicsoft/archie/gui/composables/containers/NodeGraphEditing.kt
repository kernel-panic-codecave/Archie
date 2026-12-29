package net.kernelpanicsoft.archie.gui.composables.containers

import net.minecraft.network.chat.Component

/** Where a node is on the canvas, in pixels before zoom. See [NodeGraphEditing.positionOf]. */
data class NodeOffset(val x: Int, val y: Int)

/** The shape a port is drawn as. Use different shapes to show which ports can be connected. */
enum class PortShape {
	/** A filled square. The plain one, and what a graph that makes no distinction shows everywhere. */
	SQUARE,

	/** A filled circle. */
	CIRCLE,

	/** A square stood on its corner. */
	DIAMOND,

	/** A circle with its middle left out, on the same footprint as [CIRCLE]. */
	RING,

	/** A triangle pointing the way the graph flows, which is set by [RootAlignment]. */
	TRIANGLE,
}

/** What a connection nodule is drawn in unless [NodeGraphEditing.portColor] says otherwise. */
const val DEFAULT_PORT_COLOR: Int = 0xFFB8C4D0.toInt()

/**
 * Makes a [NodeTreeView] editable. Everything is optional: with only [onBackgroundClick], for example, the
 * view gets a context menu and nothing else.
 *
 * Don't put clickable widgets in the nodes, as they take the presses that would otherwise drag a node or a
 * connection. Use [onNodeClick] instead.
 *
 * A port is a dot on a node's edge that connections are dragged from and to. Ports are counted from the top of
 * each side, starting at 0. A slot of `-1` means that no port was named, for example because a connection was
 * dropped on the node itself.
 *
 * @param T the type of the nodes, as in [NodeTreeView]
 * @property positionOf where a node is, or `null` to place it automatically. Only nodes with a position can be
 *   moved. Forget all positions to go back to the automatic layout.
 * @property onNodeMoved called when a node is dragged, with its new position in content pixels. When a node
 *   that was placed automatically is first dragged, it's also called with the position it had.
 * @property onNodeClick called when a node is clicked without being dragged, with the button and the point on
 *   the screen
 * @property onBackgroundClick called when empty canvas is clicked, with the button and the point both on the
 *   screen, for opening a menu, and on the canvas, for adding a node
 * @property onTidy shows a button on the canvas that calls this, meant for forgetting every position. `null`
 *   for no button.
 * @property ports whether nodes have ports
 * @property inputCount how many inputs a node has
 * @property outputCount how many outputs a node has
 * @property producerOutput which of the producer's outputs feeds an input of the consumer. Only needed if
 *   nodes have more than one output.
 * @property portShape the shape of a port
 * @property portLabel the text next to a port, inside the node, or `null` for none
 * @property portTooltip the lines shown when the mouse is over a port. Return a list, as line breaks within a
 *   line aren't supported.
 * @property portColor the colour of a port, as ARGB
 * @property canConnect whether a connection from the producer to the consumer is allowed. Asked while it's
 *   being dragged. Treat a slot of `-1` as any port.
 * @property producerAt the node connected to an input, or `null` if there's none. Dragging from an input that's
 *   connected picks up that connection.
 * @property onDisconnect called when a connection is pulled off an input. If it's then dropped on another,
 *   [onConnect] is called as well.
 * @property portInset how far down a node's edge the ports start, in the node's own pixels. Use it to keep them
 *   off a title bar. The node is made taller to fit.
 * @property onConnect called when a connection allowed by [canConnect] is made. It always goes from producer to
 *   consumer, whichever end was dragged. If a slot is `-1`, choose one.
 * @property isSelected whether a node is selected. Selected nodes are outlined and dragged together.
 * @property onBoxSelect lets the left button draw a selection box on empty canvas, and the middle button pan.
 *   Called with every node in the box and its position, or with none when empty canvas is clicked. With `null`,
 *   the left button pans.
 */
class NodeGraphEditing<T>(
	val positionOf: (T) -> NodeOffset? = { null },
	val onNodeMoved: (node: T, x: Int, y: Int) -> Unit = { _, _, _ -> },
	val onNodeClick: (node: T, button: Int, screenX: Int, screenY: Int) -> Unit = { _, _, _, _ -> },
	val onBackgroundClick: (button: Int, screenX: Int, screenY: Int, contentX: Int, contentY: Int) -> Unit = { _, _, _, _, _ -> },
	val onTidy: (() -> Unit)? = null,
	val ports: Boolean = false,
	val inputCount: (T) -> Int = { 1 },
	val outputCount: (T) -> Int = { 1 },
	val portShape: (node: T, input: Boolean, slot: Int) -> PortShape = { _, _, _ -> PortShape.SQUARE },
	val portColor: (node: T, input: Boolean, slot: Int) -> Int = { _, _, _ -> DEFAULT_PORT_COLOR },
	val portLabel: (node: T, input: Boolean, slot: Int) -> Component? = { _, _, _ -> null },
	val portInset: (T) -> Int = { 0 },
	val portTooltip: (node: T, input: Boolean, slot: Int) -> List<Component> = { _, _, _ -> emptyList() },
	val producerAt: (consumer: T, inputIndex: Int) -> T? = { _, _ -> null },
	val producerOutput: (consumer: T, inputIndex: Int) -> Int = { _, _ -> 0 },
	val onDisconnect: (consumer: T, inputIndex: Int) -> Unit = { _, _ -> },
	val canConnect: (producer: T, producerSlot: Int, consumer: T, consumerSlot: Int) -> Boolean = { _, _, _, _ -> true },
	val onConnect: (producer: T, producerSlot: Int, consumer: T, consumerSlot: Int) -> Unit = { _, _, _, _ -> },
	val isSelected: (T) -> Boolean = { false },
	val onBoxSelect: ((Map<T, NodeOffset>) -> Unit)? = null,
)
