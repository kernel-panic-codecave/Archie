package net.kernelpanicsoft.archie.gui.composables.basic

import androidx.compose.runtime.Composable
import net.kernelpanicsoft.archie.gui.layout.Layout
import net.kernelpanicsoft.archie.gui.layout.MeasureResult
import net.kernelpanicsoft.archie.gui.modifiers.Modifier
import net.kernelpanicsoft.archie.gui.modifiers.fillMaxSize

/**
 * Empty space. Takes up all that's left in its parent, which pushes the widgets around it apart:
 * ```kotlin
 * Row {
 *     Text(Component.literal("Left"))
 *     Spacer()
 *     Text(Component.literal("Right"))
 * }
 * ```
 * For a gap of a certain size, use `Modifier.size(width, height)`.
 */
@Composable
fun Spacer(modifier: Modifier = Modifier) {
    Layout(
        name = "Spacer",
        measurePolicy = { _, _, constraints ->
            MeasureResult(constraints.minWidth, constraints.minHeight) {}
        },
        modifier = modifier.fillMaxSize(),
    )
}
