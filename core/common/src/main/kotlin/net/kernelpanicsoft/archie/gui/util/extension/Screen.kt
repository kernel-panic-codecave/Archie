package net.kernelpanicsoft.archie.gui.util.extension

import net.kernelpanicsoft.archie.gui.layout.LayoutNode
import net.kernelpanicsoft.archie.gui.modifiers.input.*
import net.kernelpanicsoft.archie.gui.nodes.UINode
import net.minecraft.client.gui.screens.Screen

// ─────────────────────────────────────────────────────────────────────────────
// Generic traversal
// ─────────────────────────────────────────────────────────────────────────────

/**
 * Passes an event to a node and its children, those in front first, until it's consumed.
 *
 * @param node where to start
 * @param event the event
 * @param condition whether a node can get the event
 * @param process passes the event to a node's modifiers
 */
internal fun <T : InputEvent> Screen.processInputEvent(
    node: LayoutNode,
    event: T,
    condition: (LayoutNode) -> Boolean = { true },
    process: (LayoutNode, T) -> Unit,
) {
    for (child in node.childrenDescendingZ()) {
        if (event.isConsumed) break
        processInputEvent(child, event, condition, process)
    }
    if (!event.isConsumed && condition(node)) {
        process(node, event)
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Pointer (mouse) events
// ─────────────────────────────────────────────────────────────────────────────

/**
 * Updates which nodes the mouse is on, and sends ENTER or EXIT to those that changed.
 *
 * Each gets an event of its own. If they shared one, the first to consume it would keep it from the others, and they
 * could stay hovered. It depends on where the nodes are and not on the mouse moving, so it's right after scrolling too.
 */
internal fun reconcilePointerHover(node: LayoutNode, mouseX: Double, mouseY: Double) {
    val inside = node.isBounded(mouseX.toInt(), mouseY.toInt())
    if (inside != node.isPointerInside) {
        node.isPointerInside = inside
        val eventType = if (inside) PointerEventType.ENTER else PointerEventType.EXIT
        val event = BasicPointerEvent(eventType, mouseX, mouseY)
        node.modifier.foldIn(Unit) { _, el ->
            if (el is OnPointerEventModifier<*> && el.eventType == eventType)
                @Suppress("UNCHECKED_CAST")
                (el.onEvent as (UINode, PointerEvent) -> Unit)(node, event)
        }
    }
    // Recomposition can change the children on another thread meanwhile.
    for (child in node.children.toList()) reconcilePointerHover(child, mouseX, mouseY)
}

/**
 * Passes a mouse event to the nodes the mouse is on.
 *
 * @param button the [MouseButton], or [MouseButton.NONE] if the event has none
 * @param global whether to pass it to every node instead
 * @return the event. Check [PointerEvent.bypassSuper] before calling Minecraft's own code.
 */
@Suppress("NOTHING_TO_INLINE")
internal inline fun Screen.processPointerEvent(
    node: LayoutNode,
    mouseX: Double,
    mouseY: Double,
    eventType: PointerEventType,
    button: Int = MouseButton.NONE,
    global: Boolean = false,
    noinline condition: (LayoutNode) -> Boolean = { it.isBounded(mouseX.toInt(), mouseY.toInt()) },
): PointerEvent {
    val event = BasicPointerEvent(eventType, mouseX, mouseY, button)
    processInputEvent(node, event, if (global) { _ -> true } else condition) { currentNode, currentEvent ->
        currentNode.modifier.foldIn(Unit) { _, el ->
            if (el is OnPointerEventModifier<*> && el.eventType == eventType && (global || !currentEvent.isConsumed))
                @Suppress("UNCHECKED_CAST")
                (el.onEvent as (UINode, PointerEvent) -> Unit)(currentNode, event)
        }
    }
    return event
}

/**
 * Passes a scroll event to the nodes.
 *
 * @return the event
 */
@Suppress("NOTHING_TO_INLINE")
internal inline fun Screen.processScrollEvent(
    node: LayoutNode,
    mouseX: Double,
    mouseY: Double,
    scrollX: Double,
    scrollY: Double,
    eventType: PointerEventType,
    global: Boolean = false,
): ScrollEvent {
    val event = ScrollEvent(eventType, mouseX, mouseY, scrollX, scrollY)
    processInputEvent(
        node, event,
        if (global) { _ -> true } else { n -> n.isBounded(mouseX.toInt(), mouseY.toInt()) },
    ) { currentNode, currentEvent ->
        currentNode.modifier.foldIn(Unit) { _, el ->
            if (el is OnPointerEventModifier<*> && el.eventType == eventType && (global || !currentEvent.isConsumed))
                @Suppress("UNCHECKED_CAST")
                (el.onEvent as (UINode, PointerEvent) -> Unit)(currentNode, event)
        }
    }
    return event
}

/**
 * Passes a drag event to the nodes.
 *
 * @return the event
 */
@Suppress("NOTHING_TO_INLINE")
internal inline fun Screen.processDragEvent(
    node: LayoutNode,
    mouseX: Double,
    mouseY: Double,
    button: Int,
    dragX: Double,
    dragY: Double,
    eventType: PointerEventType,
    global: Boolean = false,
): DragEvent {
    val event = DragEvent(eventType, mouseX, mouseY, button, dragX, dragY)
    processInputEvent(
        node, event,
        if (global) { _ -> true } else { n -> n.isBounded(mouseX.toInt(), mouseY.toInt()) },
    ) { currentNode, currentEvent ->
        currentNode.modifier.foldIn(Unit) { _, el ->
            if (el is OnPointerEventModifier<*> && el.eventType == eventType && (global || !currentEvent.isConsumed))
                @Suppress("UNCHECKED_CAST")
                (el.onEvent as (UINode, PointerEvent) -> Unit)(currentNode, event)
        }
    }
    return event
}

// ─────────────────────────────────────────────────────────────────────────────
// Keyboard events
// ─────────────────────────────────────────────────────────────────────────────

/**
 * Passes a key press to the nodes.
 *
 * @return the event
 */
@Suppress("NOTHING_TO_INLINE")
internal inline fun Screen.processKeyEvent(
    node: LayoutNode,
    keyCode: Int,
    scanCode: Int,
    modifiers: Int,
): KeyEvent {
    val event = KeyEvent(keyCode, scanCode, modifiers)
    processInputEvent(node, event) { currentNode, currentEvent ->
        currentNode.modifier.foldIn(Unit) { _, el ->
            if (el is OnKeyEventModifier && !currentEvent.isConsumed)
                el.onEvent(currentNode, currentEvent)
        }
    }
    return event
}

/**
 * Passes a typed character to the nodes.
 *
 * @return the event
 */
@Suppress("NOTHING_TO_INLINE")
internal inline fun Screen.processCharEvent(
    node: LayoutNode,
    codePoint: Char,
    modifiers: Int,
): CharEvent {
    val event = CharEvent(codePoint, modifiers)
    processInputEvent(node, event) { currentNode, currentEvent ->
        currentNode.modifier.foldIn(Unit) { _, el ->
            if (el is OnCharTypedModifier && !currentEvent.isConsumed)
                el.onEvent(currentNode, currentEvent)
        }
    }
    return event
}
