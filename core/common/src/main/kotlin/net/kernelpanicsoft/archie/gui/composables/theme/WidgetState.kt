package net.kernelpanicsoft.archie.gui.composables.theme

import net.kernelpanicsoft.archie.gui.theme.ComposableTheme

/**
 * Picks the [TextureStates] state to draw a widget with.
 * ```kotlin
 * val state = WidgetState.resolve(
 *     composableTheme, variant,
 *     WidgetState.clicked(checked), WidgetState.focused(isHovered || isFocused),
 *     enabled = enabled,
 * )
 * ```
 */
object WidgetState {
    /**
     * Something that can be true of a widget, such as being hovered.
     *
     * @property name its state in the theme
     * @property active whether it's true at the moment
     */
    data class Axis(val name: String, val active: Boolean)

    /**
     * Whether the mouse is on the widget or it has keyboard focus. They look the same, so pass `isHovered || isFocused`.
     */
    fun focused(active: Boolean) = Axis(TextureStates.FOCUSED, active)

    /** Whether the widget is on, selected, pressed or being dragged. */
    fun clicked(active: Boolean) = Axis(TextureStates.CLICKED, active)

    /**
     * The state to draw, one that [theme] has for [variant].
     *
     * If several [axes] are active, it's the combination of them, such as `"clicked_and_focused"`, or else the first one
     * the theme has. If the theme has none of them, it's [TextureStates.DEFAULT].
     *
     * @param axes what's true of the widget, most important first
     * @param enabled if `false`, the result is [TextureStates.DISABLED], if the theme has that
     */
    fun resolve(theme: ComposableTheme, variant: String, vararg axes: Axis, enabled: Boolean = true): String {
        if (!enabled && theme.hasState(TextureStates.DISABLED, variant)) return TextureStates.DISABLED

        val active = axes.filter { it.active }
        if (active.isEmpty()) return TextureStates.DEFAULT

        val compositeKey = active.joinToString("_and_") { it.name }
        if (theme.hasState(compositeKey, variant)) return compositeKey

        active.forEach { axis ->
            if (theme.hasState(axis.name, variant)) return axis.name
        }

        return TextureStates.DEFAULT
    }
}
