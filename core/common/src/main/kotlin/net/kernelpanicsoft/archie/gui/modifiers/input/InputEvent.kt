package net.kernelpanicsoft.archie.gui.modifiers.input

/** An input event. It's passed to the nodes from the innermost outwards, until one [consumes][consume] it. */
sealed class InputEvent {
    /** Whether a handler has consumed the event, so that no others get it. */
    internal var isConsumed: Boolean = false
        private set

    /**
     * When `true`, the screen method that triggered this event will bypass the Minecraft
     * `super` call (i.e. return `true` to absorb the input at the screen level).
     */
    internal var bypassSuper: Boolean = false
        private set

    /**
     * Keeps other handlers from getting the event.
     *
     * @param bypassSuperCall whether to also keep it from Minecraft's own screen code
     */
    fun consume(bypassSuperCall: Boolean = false) {
        isConsumed = true
        bypassSuper = bypassSuperCall
    }
}

/** GLFW mouse button numbers, plus the value events that no button produced carry. */
object MouseButton {
    /** For events without a button, such as moving or scrolling. */
    const val NONE = -1

    /** The primary button. */
    const val LEFT = 0

    /** The secondary button. */
    const val RIGHT = 1

    /** The wheel button. */
    const val MIDDLE = 2
}

/**
 * A mouse event.
 *
 * @property type what happened
 * @property mouseX the mouse's position on the screen
 * @property mouseY the mouse's position on the screen
 * @property button the [MouseButton], or [MouseButton.NONE] if the event has none
 */
sealed class PointerEvent(
    val type: PointerEventType,
    val mouseX: Double,
    val mouseY: Double,
    val button: Int = MouseButton.NONE,
) : InputEvent()

/** A basic pointer event carrying position, type and, for a press or release, the [MouseButton] it came from. */
class BasicPointerEvent(
    type: PointerEventType,
    mouseX: Double,
    mouseY: Double,
    button: Int = MouseButton.NONE,
) : PointerEvent(type, mouseX, mouseY, button)

/**
 * The mouse wheel was turned.
 *
 * @property scrollX how far to the side
 * @property scrollY how far up or down
 */
class ScrollEvent(
    type: PointerEventType = PointerEventType.SCROLL,
    mouseX: Double,
    mouseY: Double,
    val scrollX: Double,
    val scrollY: Double,
) : PointerEvent(type, mouseX, mouseY)

/**
 * The mouse was moved with a button held.
 *
 * @property dragX how far it moved horizontally since the last event
 * @property dragY how far it moved vertically since the last event
 */
class DragEvent(
    type: PointerEventType = PointerEventType.DRAG,
    mouseX: Double,
    mouseY: Double,
    button: Int,
    val dragX: Double,
    val dragY: Double,
) : PointerEvent(type, mouseX, mouseY, button)

/**
 * A key was pressed.
 *
 * @property keyCode the key, one of GLFW's `GLFW_KEY` constants
 * @property scanCode the key's number on this keyboard
 * @property modifiers which of Shift, Ctrl and Alt were held, as bits. It can have others too, such as Caps Lock.
 */
data class KeyEvent(
    val keyCode: Int,
    val scanCode: Int,
    val modifiers: Int,
) : InputEvent()

/**
 * A character was typed.
 *
 * @property codePoint the character
 * @property modifiers which of Shift, Ctrl and Alt were held, as bits
 */
data class CharEvent(
    val codePoint: Char,
    val modifiers: Int,
) : InputEvent()
