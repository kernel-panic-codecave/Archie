package net.kernelpanicsoft.archie.gui.focus

import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.compositionLocalOf
import net.kernelpanicsoft.archie.gui.layout.LayoutNode

/** Scrolls a widget into view when it's focused with the keyboard. A `Scrollable` is one. */
fun interface BringIntoViewParent {
    /** Called with a descendant [LayoutNode] that just gained focus. */
    fun bringIntoView(node: LayoutNode)
}

/** Provides the nearest ancestor `Scrollable`'s [BringIntoViewParent], if any. */
val LocalBringIntoViewParent: ProvidableCompositionLocal<BringIntoViewParent?> = compositionLocalOf { null }
