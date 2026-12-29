package net.kernelpanicsoft.archie.gui.modifiers.input

import androidx.compose.runtime.Stable
import net.kernelpanicsoft.archie.gui.nodes.UINode
import net.kernelpanicsoft.archie.gui.modifiers.Modifier

/** Identifies the type of pointer (mouse) interaction that triggers an event handler. */
enum class PointerEventType {
    /** The primary or secondary mouse button was pressed inside the node's bounds. */
    PRESS,
    /**
     * A mouse button was pressed anywhere on the screen regardless of bounds.
     * Useful for detecting clicks outside a focused element.
     */
    GLOBAL_PRESS,
    /** A mouse button was released inside the node's bounds. */
    RELEASE,
    /** A mouse button was released anywhere on the screen. */
    GLOBAL_RELEASE,
    /** The mouse cursor moved while inside the node's bounds. */
    MOVE,
    /** The mouse cursor entered the node's bounds from outside. */
    ENTER,
    /** The mouse cursor left the node's bounds. */
    EXIT,
    /** The mouse wheel was scrolled over the node. */
    SCROLL,
    /** The mouse wheel was scrolled anywhere on the screen. */
    GLOBAL_SCROLL,
    /** The mouse was dragged (button held + moved) over the node. */
    DRAG,
    /** The mouse was dragged anywhere on the screen. */
    GLOBAL_DRAG,
}

/** Milliseconds a press must be held to qualify as a long-click. */
const val LONG_CLICK_THRESHOLD = 500

/** Milliseconds within which two successive presses qualify as a double-click. */
const val DOUBLE_CLICK_THRESHOLD = 300

/**
 * Handles one type of mouse event. With several of the same type on one node, they're called in order until one consumes
 * the event.
 *
 * @param T the type of node
 * @param eventType the type of event
 * @param onEvent called with the node and the event
 */
data class OnPointerEventModifier<T : UINode>(
    val eventType: PointerEventType,
    val onEvent: (T, PointerEvent) -> Unit,
) : Modifier.Element<OnPointerEventModifier<*>> {
    override fun mergeWith(other: OnPointerEventModifier<*>): OnPointerEventModifier<*> = other
    override fun toString(): String = "OnPointerEventModifier(eventType=${eventType.name})"
}

/**
 * Calls [onEvent] for mouse events of this [type].
 *
 * @param T the type of node, usually [UINode]
 */
@Stable
fun <T : UINode> Modifier.onPointerEvent(
    type: PointerEventType,
    onEvent: (T, PointerEvent) -> Unit,
): Modifier = this then OnPointerEventModifier(type, onEvent)

/**
 * Calls [onScrollEvent] when the mouse wheel is turned.
 *
 * @param T the type of node, usually [UINode]
 * @param global whether to include scrolling elsewhere on the screen
 */
@Suppress("UNCHECKED_CAST")
@Stable
fun <T : UINode> Modifier.onScroll(
    global: Boolean = false,
    onScrollEvent: (T, ScrollEvent) -> Unit,
): Modifier = this then OnPointerEventModifier(
    if (global) PointerEventType.GLOBAL_SCROLL else PointerEventType.SCROLL,
    onScrollEvent as (T, PointerEvent) -> Unit,
)

/**
 * Calls [onDragEvent] when the mouse is dragged.
 *
 * @param T the type of node, usually [UINode]
 * @param global whether to include dragging elsewhere on the screen
 */
@Suppress("UNCHECKED_CAST")
@Stable
fun <T : UINode> Modifier.onDrag(
    global: Boolean = false,
    onDragEvent: (T, DragEvent) -> Unit,
): Modifier = this then OnPointerEventModifier(
    if (global) PointerEventType.GLOBAL_DRAG else PointerEventType.DRAG,
    onDragEvent as (T, PointerEvent) -> Unit,
)

/**
 * Handles clicks, double clicks and long clicks. At least one is needed.
 *
 * [onClick] is also called after a long click or a double click, unless that consumed the event.
 *
 * @param T the type of node, usually [UINode]
 * @param onLongClick called on release if the button was held for more than [LONG_CLICK_THRESHOLD] milliseconds
 * @param onDoubleClick called on a second press within [DOUBLE_CLICK_THRESHOLD] milliseconds
 * @param onClick called on release
 */
@Stable
fun <T : UINode> Modifier.combinedClickable(
    onLongClick: ((T, PointerEvent) -> Unit)? = null,
    onDoubleClick: ((T, PointerEvent) -> Unit)? = null,
    onClick: ((T, PointerEvent) -> Unit)? = null,
): Modifier {
    require(onClick != null || onLongClick != null || onDoubleClick != null) {
        "You must specify at least one click handler"
    }
    var mod = this

    if (onLongClick != null) {
        var clickStart = 0L
        mod = mod
            .onPointerEvent<T>(PointerEventType.PRESS) { _, _ -> clickStart = System.currentTimeMillis() }
            .onPointerEvent<T>(PointerEventType.RELEASE) { node, event ->
                if (clickStart != 0L && (System.currentTimeMillis() - clickStart) > LONG_CLICK_THRESHOLD) {
                    clickStart = 0L
                    onLongClick(node, event)
                }
            }
    }
    if (onDoubleClick != null) {
        var clickStart = 0L
        mod = mod.onPointerEvent<T>(PointerEventType.PRESS) { node, event ->
            if (clickStart != 0L && (System.currentTimeMillis() - clickStart) < DOUBLE_CLICK_THRESHOLD) {
                clickStart = 0L
                return@onPointerEvent onDoubleClick(node, event)
            }
            clickStart = System.currentTimeMillis()
        }
    }
    if (onClick != null) mod = mod.onPointerEvent(PointerEventType.RELEASE, onClick)

    return mod
}
