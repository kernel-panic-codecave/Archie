package net.kernelpanicsoft.archie.gui.composables.containers

import net.minecraft.network.chat.Component

/**
 * A node's own place on the canvas, in content pixels before zoom - see
 * [NodeGraphEditing.positionOf].
 */
data class NodeOffset(val x: Int, val y: Int)

/**
 * The shape a connection nodule is drawn as.
 *
 * A graph whose wires mean more than one thing needs its ports to say which is which before one is
 * grabbed: a player should be able to see that a port carries control rather than a value without
 * reading a tooltip or pulling on it and being refused.
 */
enum class PortShape {
	/** A filled square. The plain one, and what a graph that makes no distinction shows everywhere. */
	SQUARE,

	/** A filled circle. */
	CIRCLE,

	/** A square stood on its corner. */
	DIAMOND,

	/** A circle with its middle left out, on the same footprint as [CIRCLE]. */
	RING,

	/**
	 * A triangle lying on its side, pointing the way the graph flows.
	 *
	 * Which way that is comes from the view's own [RootAlignment], not from the port: every
	 * triangle on a canvas points the same way, so they read as the direction of travel rather than
	 * as each port's private opinion.
	 */
	TRIANGLE,
}

/** What a connection nodule is drawn in unless [NodeGraphEditing.portColor] says otherwise. */
const val DEFAULT_PORT_COLOR: Int = 0xFFB8C4D0.toInt()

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
 * @property onNodeClick a node was clicked without being dragged, with the mouse button and the
 *   screen point it was clicked at - which is where a menu about that node should open.
 * @property onBackgroundClick empty canvas was clicked, with the button and the point in **both**
 *   spaces - the screen point a context menu should open at, and the content point whatever it adds
 *   should be placed at. They differ by the pan and are both needed: a menu drawn in a layer sits in
 *   screen space, and a node lives in the graph's own.
 * @property onTidy when given, the canvas shows a corner control beside its fullscreen button that
 *   calls this - for handing every node back to the automatic layout by forgetting their positions.
 *   `null` shows no such control, which is right for a graph that never places nodes by hand.
 * @property ports whether to draw connection nodules on a node's sides. They are what a connection
 *   is dragged between, so a graph that connects wants them; one that is only dragged around does
 *   not.
 * @property inputCount how many operands a node takes, and so how many nodules its input side
 *   shows, spread evenly down that edge. `0` draws none, which is what a node that reads nothing -
 *   a constant, a value picked from elsewhere - should show.
 * @property outputCount how many separate things a node produces, and so how many nodules its
 *   output side shows, spread evenly down that edge the way [inputCount]'s are. `0` draws none,
 *   which is what the end of a graph shows. More than one is what lets a node whose outputs mean
 *   different things - a value here, a branch of control there - be wired to separately.
 * @property producerOutput which of the producer's outputs feeds a consumer's given operand.
 *   Asked so a settled connection is drawn from the nodule it actually leaves, and so picking one
 *   up keeps hold of that end; a graph whose nodes produce one thing never needs to answer.
 * @property portShape what shape to draw a given nodule as - see [PortShape]. Asked per port, so
 *   one node can show a control port and a value port side by side.
 * @property portLabel what to write beside a given nodule, or `null` for one that needs no saying.
 * @property portTooltip the lines to show while the pointer rests on a given nodule, empty for one
 *   with nothing to add. A list rather than one component carrying line feeds, because a tooltip
 *   lays out the lines it is given and a `\n` inside one of them is drawn as a character. Shown rather than written beside it because it is read on demand: a graph
 *   whose every nodule carried its own running commentary would be unreadable at a glance, and a
 *   label that grew and shrank with what it said would move the node it is attached to.
 *   Drawn inside the node's own edge, so a node with several ports says which is which without a
 *   player having to pull on one to find out. A node with one obvious port is better without.
 * @property portColor what colour to draw a given nodule in, packed ARGB. For a graph whose ports
 *   carry types worth telling apart at a glance; defaults to [DEFAULT_PORT_COLOR] everywhere.
 * @property canConnect whether [onConnect] would accept this pairing, asked while a connection is
 *   being dragged so the view can show it will not take. `producer` is the node that would feed
 *   `consumer`. Either slot is `-1` where the gesture has not named one - a connection dropped on a
 *   node's body rather than on a particular nodule - so an editor that cares about which port is
 *   being joined should treat `-1` as "any of them would do".
 * @property producerAt what currently feeds a node's given operand, or `null` for one nothing
 *   feeds. Dragging a nodule that already holds a connection picks that connection *up* rather than
 *   starting a new one, so the view has to be able to ask what it just grabbed.
 * @property onDisconnect an operand's connection was pulled off - dropped on empty canvas, or moved
 *   somewhere else, in which case this fires alongside [onConnect] for the new home.
 * @property portInset how far down a node's own edge its nodules start, in the node's own unzoomed
 *   pixels - the canvas scales it with everything else. For a node drawing a title bar across its
 *   full width: nodules spread over the whole edge would sit on top of it, and a title that has to
 *   dodge them is not a title bar. Nothing above the inset carries a nodule, so the room it takes
 *   is added to the height a node is held to rather than taken out of what its ports had.
 * @property onConnect a connection was dragged from `producer` to `consumer` and [canConnect]
 *   allowed it. Which end was grabbed decides the direction: pulling from a node's input side makes
 *   whatever it lands on the producer, and from its output side makes it the consumer. Either slot
 *   is `-1` where the gesture named none, leaving that end to choose - a connection dropped on a
 *   node's body says which nodes to join and nothing about which ports.
 * @property isSelected whether a node is part of the selection, which the canvas outlines. Dragging
 *   a selected node moves every selected node by the same amount.
 * @property onBoxSelect when given, dragging with the left button across empty canvas draws a
 *   selection box instead of panning - the middle button pans instead - and letting go reports every
 *   node the box touched, with where each is in content pixels. A click on empty canvas reports none,
 *   which is how a selection is cleared. `null` leaves empty canvas to pan as before.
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
