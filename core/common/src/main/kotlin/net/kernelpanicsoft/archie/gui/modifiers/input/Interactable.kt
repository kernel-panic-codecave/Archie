package net.kernelpanicsoft.archie.gui.modifiers.input

import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import net.kernelpanicsoft.archie.gui.focus.BringIntoViewParent
import net.kernelpanicsoft.archie.gui.focus.LocalBringIntoViewParent
import net.kernelpanicsoft.archie.gui.interaction.DragInteraction
import net.kernelpanicsoft.archie.gui.interaction.FocusInteraction
import net.kernelpanicsoft.archie.gui.interaction.HoverInteraction
import net.kernelpanicsoft.archie.gui.interaction.MutableInteractionSource
import net.kernelpanicsoft.archie.gui.interaction.PressInteraction
import net.kernelpanicsoft.archie.gui.interaction.collectIsFocusedAsState
import net.kernelpanicsoft.archie.gui.modifiers.Modifier
import net.kernelpanicsoft.archie.gui.nodes.UINode
import org.lwjgl.glfw.GLFW

/** The keys that press a focused widget, the same as in Minecraft. */
internal val ACTIVATION_KEYS: IntArray = intArrayOf(GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER, GLFW.GLFW_KEY_SPACE)

/**
 * Lets a node be focused with Tab, the arrow keys or a controller mod. Added by [focusable].
 *
 * @property focused whether it's focused, set by Minecraft
 * @property interactionSource gets the changes of focus, if there is one
 * @property bringIntoViewParent the scrollable that the node is in, which scrolls it into view
 */
internal data class FocusableModifier(
    val focused: MutableState<Boolean>,
    val interactionSource: MutableInteractionSource? = null,
    val bringIntoViewParent: BringIntoViewParent? = null,
) : Modifier.Element<FocusableModifier> {
    override fun mergeWith(other: FocusableModifier): FocusableModifier = other
    override fun toString(): String = "FocusableModifier(focused=${focused.value})"

    /** Sets [focused], and reports it if it has changed. */
    fun setFocused(value: Boolean) {
        if (focused.value == value) return
        focused.value = value
        interactionSource?.tryEmit(if (value) FocusInteraction.Focus else FocusInteraction.Unfocus)
    }
}

/**
 * Lets this widget be focused with Tab, the arrow keys or a controller mod.
 *
 * [Clickable][net.kernelpanicsoft.archie.gui.composables.input.Clickable] already does this, and handles Enter and Space.
 * Use this for a widget that reacts to other keys, as a slider does.
 *
 * @param enabled whether it can be focused
 * @param interactionSource gets the changes of focus
 */
@Composable
fun Modifier.focusable(enabled: Boolean = true, interactionSource: MutableInteractionSource? = null): Modifier {
    val focused = remember { mutableStateOf(false) }
    val bringIntoViewParent = LocalBringIntoViewParent.current
    return if (enabled) {
        this then FocusableModifier(focused, interactionSource, bringIntoViewParent)
    } else {
        focused.value = false
        this
    }
}

/**
 * Reports when the mouse enters or leaves. Read it with
 * [collectIsHoveredAsState][net.kernelpanicsoft.archie.gui.interaction.collectIsHoveredAsState].
 */
fun Modifier.hoverable(
    interactionSource: MutableInteractionSource,
    enabled: Boolean = true,
): Modifier = this
    .onPointerEvent<UINode>(PointerEventType.ENTER) { _, e ->
        if (enabled) interactionSource.tryEmit(HoverInteraction.Enter)
        e.consume()
    }
    .onPointerEvent<UINode>(PointerEventType.EXIT) { _, e ->
        interactionSource.tryEmit(HoverInteraction.Exit)
        if (enabled) e.consume()
    }

/**
 * Reports presses, with any mouse button. Read whether it's pressed with
 * [collectIsPressedAsState][net.kernelpanicsoft.archie.gui.interaction.collectIsPressedAsState].
 *
 * @param onPress called with the node and the [MouseButton]
 */
fun Modifier.pressable(
    interactionSource: MutableInteractionSource,
    enabled: Boolean = true,
    onPress: (UINode, Int) -> Unit,
): Modifier = this
    .onPointerEvent<UINode>(PointerEventType.PRESS) { node, e ->
        if (!enabled) return@onPointerEvent
        interactionSource.tryEmit(PressInteraction.Press)
        onPress(node, e.button)
        e.consume(true)
    }
    .onPointerEvent<UINode>(PointerEventType.GLOBAL_RELEASE) { _, _ ->
        interactionSource.tryEmit(PressInteraction.Release)
    }

/** The direction of a [draggable]. */
enum class Orientation { Horizontal, Vertical }

/** Receives the movement of a [draggable]. Create it with [rememberDraggableState]. */
fun interface DraggableState {
    /** Called with the drag delta, in pixels along the gesture's [Orientation], for each drag update. */
    fun dispatchRawDelta(delta: Float)
}

/** Remembers a [DraggableState] that forwards each delta to the latest [onDelta]. */
@Composable
fun rememberDraggableState(onDelta: (Float) -> Unit): DraggableState {
    val onDeltaState = rememberUpdatedState(onDelta)
    return remember { DraggableState { delta -> onDeltaState.value(delta) } }
}

/**
 * Reports dragging along [orientation] to [state].
 *
 * It only reports how far the mouse moved, not where it is. For a widget that jumps to the mouse when pressed, handle the
 * press separately.
 */
fun Modifier.draggable(
    state: DraggableState,
    orientation: Orientation,
    enabled: Boolean = true,
    interactionSource: MutableInteractionSource? = null,
    onDragStarted: () -> Unit = {},
    onDragStopped: () -> Unit = {},
): Modifier = this
    .onPointerEvent<UINode>(PointerEventType.PRESS) { _, e ->
        if (!enabled) return@onPointerEvent
        interactionSource?.tryEmit(DragInteraction.Start)
        onDragStarted()
        e.consume(true)
    }
    .onDrag<UINode> { _, e ->
        if (!enabled) return@onDrag
        state.dispatchRawDelta((if (orientation == Orientation.Horizontal) e.dragX else e.dragY).toFloat())
        e.consume()
    }
    .onPointerEvent<UINode>(PointerEventType.GLOBAL_RELEASE) { _, _ ->
        interactionSource?.tryEmit(DragInteraction.Stop)
        onDragStopped()
    }

/**
 * Makes this widget something that's on or off. It can be hovered, focused and pressed, and calls [onValueChange] with the
 * opposite of its value when clicked, or when Enter or Space is pressed.
 */
@Composable
fun Modifier.toggleable(
    value: Boolean,
    enabled: Boolean = true,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    onValueChange: (Boolean) -> Unit,
): Modifier {
    val isFocused by interactionSource.collectIsFocusedAsState()
    return this
        .focusable(enabled = enabled, interactionSource = interactionSource)
        .onKeyEvent { _, e ->
            if (enabled && isFocused && e.keyCode in ACTIVATION_KEYS) {
                onValueChange(!value)
                e.consume(bypassSuperCall = true)
            }
        }
        .hoverable(interactionSource, enabled = enabled)
        .pressable(interactionSource, enabled = enabled, onPress = { _, _ -> onValueChange(!value) })
}

/**
 * Makes this widget one of several options. It can be hovered, focused and pressed, and calls [onClick] when clicked, or
 * when Enter or Space is pressed. That includes when it's already selected.
 */
@Composable
fun Modifier.selectable(
    selected: Boolean,
    enabled: Boolean = true,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    onClick: () -> Unit,
): Modifier {
    val isFocused by interactionSource.collectIsFocusedAsState()
    return this
        .focusable(enabled = enabled, interactionSource = interactionSource)
        .onKeyEvent { _, e ->
            if (enabled && isFocused && e.keyCode in ACTIVATION_KEYS) {
                onClick()
                e.consume(bypassSuperCall = true)
            }
        }
        .hoverable(interactionSource, enabled = enabled)
        .pressable(interactionSource, enabled = enabled, onPress = { _, _ -> onClick() })
}
