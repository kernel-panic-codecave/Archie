package net.kernelpanicsoft.archie.gui.composables.containers

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import net.kernelpanicsoft.archie.gui.LocalContainerScreen
import net.kernelpanicsoft.archie.gui.PlayerSlots
import net.kernelpanicsoft.archie.gui.layout.Alignment
import net.kernelpanicsoft.archie.gui.layout.Box
import net.kernelpanicsoft.archie.gui.layout.Column
import net.kernelpanicsoft.archie.gui.modifiers.Modifier
import net.kernelpanicsoft.archie.gui.modifiers.onGloballyPositioned
import net.kernelpanicsoft.archie.gui.modifiers.position.offset
import net.kernelpanicsoft.archie.gui.modifiers.position.padding
import net.kernelpanicsoft.archie.gui.modifiers.width
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen

/**
 * The gap between a container and the player inventory below it, in pixels. The same as in Minecraft's own
 * screens.
 */
const val PLAYER_INVENTORY_GAP: Int = 14

/**
 * A container screen laid out like a chest's: the content on top and the player inventory below. The titles of
 * both are placed to match.
 * ```
 * ┌─────────────────────┐
 * │ Title               │
 * │ [content]           │
 * │ Inventory           │
 * │ [inventory 3×9]     │
 * │ [hotbar 1×9]        │
 * └─────────────────────┘
 * ```
 *
 * @param contentWidth the width of the content in pixels, 9 slots by default
 * @param content what's above the inventory
 */
@Composable
fun ContainerPanel(
    contentWidth: Int = DEFAULT_CONTENT_WIDTH,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val screen = LocalContainerScreen.current

    Panel(contentWidth = contentWidth, modifier = modifier) {
        Column {
            // Screen contents (container inventory)
            Box(
                modifier = Modifier
                    .padding(top = 10)
                    .onGloballyPositioned { coords ->
                        screen.titleLabelPos = coords
                    }
            ) {
                content()
            }
            // PlayerSlots places the inventory's title, as a layer above this screen may have taken over the row.
            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(top = PLAYER_INVENTORY_GAP).width(contentWidth)) {
                // Player inventory slots (3×9 main inventory + 1×9 hotbar)
                PlayerSlots()
            }
        }
    }
}

/**
 * A [ContainerPanel] with tabs.
 *
 * @param contentWidth the width of the content in pixels, 9 slots by default
 * @param onContentTop told how far down the panel starts, below the tabs
 * @param builder adds the tabs
 */
@Composable
fun TabContainerPanel(
    contentWidth: Int = DEFAULT_CONTENT_WIDTH,
    modifier: Modifier = Modifier,
    state: TabContainerState? = null,
    onTabSelected: (TabSpec) -> Unit = {},
    tabSpacing: Int = 2,
    scrollable: Boolean = true,
    scrollState: ScrollableState? = null,
    contentSpacing: Int = DEFAULT_CONTENT_SPACING,
    contentWrapper: @Composable ((@Composable (() -> Unit)) -> Unit)? = null,
    elevateSelected: Boolean = true,
    tabTexture: String = TabTextures.GAME,
    onContentTop: ((Int) -> Unit)? = null,
    builder: TabContainerScope.() -> Unit,
) {
    val scope = remember { TabContainerScope(contentWrapper = { content ->
        ContainerPanel(
            contentWidth = contentWidth,
            content = { contentWrapper?.invoke { content() } ?: content() },
        )
    }) }
    scope.reset()
    scope.builder()
    val tabs = scope.build()
    val resolvedState = state ?: rememberTabContainerState(tabs)

    TabContainer(
        tabs = tabs,
        state = resolvedState,
        modifier = modifier.width(contentWidth + 16),
        onTabSelected = onTabSelected,
        tabSpacing = tabSpacing,
        scrollable = scrollable,
        scrollState = scrollState,
        contentSpacing = contentSpacing,
        elevateSelected = elevateSelected,
        tabTexture = tabTexture,
        contentOverlap = TAB_PANEL_OVERLAP,
        onContentTop = onContentTop,
    )
}
