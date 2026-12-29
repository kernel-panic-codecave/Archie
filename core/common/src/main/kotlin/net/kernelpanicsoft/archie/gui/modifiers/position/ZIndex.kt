package net.kernelpanicsoft.archie.gui.modifiers.position

import androidx.compose.runtime.Stable
import net.kernelpanicsoft.archie.gui.modifiers.Modifier

/**
 * Places a node in front of or behind its siblings. It's added to that of the parent. With several on one node, the last
 * one is used.
 *
 * @property zIndex the higher, the further in front
 */
data class ZIndexModifier(val zIndex: Float) : Modifier.Element<ZIndexModifier> {
    /** When multiple z-index modifiers exist on the same node, the last one always wins. */
    override fun mergeWith(other: ZIndexModifier): ZIndexModifier = other

    override fun toString(): String = "ZIndexModifier(zIndex=$zIndex)"
}

/**
 * Places the widget in front of siblings with a lower [zIndex]. It's drawn on top of them, and gets input first.
 */
@Stable
fun Modifier.zIndex(zIndex: Float): Modifier = this then ZIndexModifier(zIndex)
