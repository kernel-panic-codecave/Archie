package net.kernelpanicsoft.archie.gui.composables.input.textfield

import androidx.compose.runtime.Immutable
import kotlin.math.max
import kotlin.math.min

/**
 * A selection in a text, or the position of the cursor if [start] and [end] are the same.
 *
 * @property start where the selection began
 * @property end where the cursor is, which can be before [start]
 */
@Immutable
data class TextRange(val start: Int, val end: Int = start) {
    /** `true` when [start] and [end] are equal (cursor, no selection). */
    val isCollapsed: Boolean get() = start == end

    /** The number of characters in the selected range. */
    val length: Int get() = max(start, end) - min(start, end)

    /** The first character of the selection. */
    val min: Int get() = minOf(start, end)

    /** The end of the selection, after its last character. */
    val max: Int get() = maxOf(start, end)

    companion object {
        /** A collapsed [TextRange] positioned at the beginning of the string. */
        val Zero = TextRange(0)
    }

    override fun toString(): String = "TextRange(start=$start, end=$end)"
}

/**
 * The state of a [TextField].
 *
 * @property text the text
 * @property selection the selection or cursor position
 * @property composition the part being entered with an input method, or `null`
 */
@Immutable
data class TextFieldValue(
    val text: String = "",
    val selection: TextRange = TextRange(text.length),
    val composition: TextRange? = null,
) {
    /** The characters currently selected by the user (empty string when the selection is collapsed). */
    val selectedText: String get() = text.substring(selection.min, selection.max)

    override fun toString(): String =
        "TextFieldValue(text='$text', selection=$selection, composition=$composition)"
}
