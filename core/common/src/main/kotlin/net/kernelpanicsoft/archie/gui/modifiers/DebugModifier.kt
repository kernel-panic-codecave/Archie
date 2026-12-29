package net.kernelpanicsoft.archie.gui.modifiers

import androidx.compose.runtime.Stable
import net.minecraft.network.chat.Component

/**
 * Text for the debug overlay (Ctrl+Shift+D), shown for the node under the mouse while Shift is held.
 *
 * @property strs lines of plain text
 * @property comps lines of formatted text
 */
data class DebugModifier(
    val strs: List<String> = emptyList(),
    val comps: List<Component> = emptyList(),
) : Modifier.Element<DebugModifier> {

    override fun mergeWith(other: DebugModifier): DebugModifier =
        DebugModifier(strs = strs + other.strs, comps = comps + other.comps)

    override fun toString(): String = strs.joinToString(", ").ifEmpty { super.toString() }

    override fun toComponent(): Component = Component.empty().apply {
        strs.map { Component.literal(it) }.forEach { append(it) }
        comps.forEach { append(it) }
    }.takeIf { it != Component.empty() } ?: Component.literal(super.toString())

    /** Returns the debug information as a list of individual [Component]s, one per item. */
    fun toComponents(): List<Component> =
        (strs.map { Component.literal(it) } + comps).ifEmpty { listOf(Component.literal(super.toString())) }
}

/** Adds lines to the debug overlay. */
@Stable
fun Modifier.debug(vararg strs: String): Modifier = this then DebugModifier(strs = strs.toList())

/** Adds formatted lines to the debug overlay. */
@Stable
fun Modifier.debug(vararg comps: Component): Modifier = this then DebugModifier(comps = comps.toList())
