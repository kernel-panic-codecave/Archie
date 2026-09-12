package net.kernelpanicsoft.archie.gui.composables.containers

/**
 * A node's own place on the canvas, in content pixels before zoom - see
 * [NodeGraphEditing.positionOf].
 */
data class NodeOffset(val x: Int, val y: Int)

/**
 * Turns a [NodeTreeView] from a picture of a graph into an editor of one.
 *
 * Everything here is optional and independent: a view given only [onBackgroundClick] gains a
 * context menu and nothing else. Passing none of it at all - the default - leaves the view exactly
 * as it was, which is what every read-only consumer wants.
 *
 * **Interaction is handled by the view, not by the node content.** A node drawn with its own
 * [net.kernelpanicsoft.archie.gui.composables.input.Clickable] would swallow the press before the
 * canvas could tell a node drag from a port drag from a pan, so a graph that edits should draw
 * inert content and take clicks through [onNodeClick] instead.
 *
 * @param T the node type, the same one [NodeTreeView] is generic over.
 * @property positionOf where a node sits, or `null` to leave it to the automatic layout. This is
 *   the whole of "unlocked": a node with a position is placed exactly there and can be dragged, one
 *   without is arranged by column and row like any other. Clearing every stored position is
 *   therefore how a graph goes back to arranging itself.
 * @property onNodeMoved a node was dragged to a new place, in content pixels. Also fired the moment
 *   an automatically-placed node is first dragged, reporting where it already was - so dragging one
 *   unlocks it where it stands rather than making it jump.
 * @property onNodeClick a node was clicked without being dragged, with the mouse button.
 * @property onBackgroundClick empty canvas was clicked, with the button and the content-space point
 *   - what a context menu opens from, and what tells it where to open.
 * @property ports whether to draw a connection nodule on each side of every node. They are what a
 *   connection is dragged between, so a graph that connects wants them; one that is only dragged
 *   around does not.
 * @property canConnect whether [onConnect] would accept this pair, asked while a connection is
 *   being dragged so the view can show it will not take. `producer` is the node that would feed
 *   `consumer`.
 * @property onConnect a connection was dragged from `producer` to `consumer` and [canConnect]
 *   allowed it. Which end was grabbed decides the direction: pulling from a node's input side makes
 *   whatever it lands on the producer, and from its output side makes it the consumer.
 */
class NodeGraphEditing<T>(
	val positionOf: (T) -> NodeOffset? = { null },
	val onNodeMoved: (node: T, x: Int, y: Int) -> Unit = { _, _, _ -> },
	val onNodeClick: (node: T, button: Int) -> Unit = { _, _ -> },
	val onBackgroundClick: (button: Int, x: Int, y: Int) -> Unit = { _, _, _ -> },
	val ports: Boolean = false,
	val canConnect: (producer: T, consumer: T) -> Boolean = { _, _ -> true },
	val onConnect: (producer: T, consumer: T) -> Unit = { _, _ -> },
)
