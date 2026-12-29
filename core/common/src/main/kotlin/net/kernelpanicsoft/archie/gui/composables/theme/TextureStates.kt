package net.kernelpanicsoft.archie.gui.composables.theme
import net.kernelpanicsoft.archie.gui.theme.ComposableTheme
import net.kernelpanicsoft.archie.gui.theme.ThemeState

/** The states a widget can have in a theme, see [ComposableTheme]. */
object TextureStates {
    /** The default idle state used when no other state applies. */
    const val DEFAULT           = "default"

    /** Used when the composable is disabled and cannot be interacted with. */
    const val DISABLED          = "disabled"

    /** The mouse is on the widget, or it has keyboard focus. */
    const val FOCUSED           = "focused"

    /** Used when the composable has been activated/checked/clicked (toggle state). */
    const val CLICKED           = "clicked"

    /** Used when the composable is both activated and focused simultaneously. */
    const val CLICKED_AND_FOCUSED = "clicked_and_focused"

    /**
     * Something not achieved yet, such as in a [NodeFrame][net.kernelpanicsoft.archie.gui.composables.containers.NodeFrame].
     */
    const val UNOBTAINED        = "unobtained"

    /** Used when the composable represents progress that's been completed. */
    const val OBTAINED          = "obtained"
}
