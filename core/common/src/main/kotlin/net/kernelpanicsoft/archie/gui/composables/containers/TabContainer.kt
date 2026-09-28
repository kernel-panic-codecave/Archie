package net.kernelpanicsoft.archie.gui.composables.containers

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import net.kernelpanicsoft.archie.gui.animation.AnimationSpec
import net.kernelpanicsoft.archie.gui.animation.animateInt
import net.kernelpanicsoft.archie.gui.composables.basic.Text
import net.kernelpanicsoft.archie.gui.composables.basic.Texture
import net.kernelpanicsoft.archie.gui.composables.theme.WidgetState
import net.kernelpanicsoft.archie.gui.interaction.MutableInteractionSource
import net.kernelpanicsoft.archie.gui.interaction.collectIsFocusedAsState
import net.kernelpanicsoft.archie.gui.interaction.collectIsHoveredAsState
import net.kernelpanicsoft.archie.gui.interaction.collectIsPressedAsState
import net.kernelpanicsoft.archie.gui.layout.Alignment
import net.kernelpanicsoft.archie.gui.layout.Arrangement
import net.kernelpanicsoft.archie.gui.layout.BoxMeasurePolicy
import net.kernelpanicsoft.archie.gui.layout.Column
import net.kernelpanicsoft.archie.gui.layout.Layout
import net.kernelpanicsoft.archie.gui.layout.MeasureResult
import net.kernelpanicsoft.archie.gui.layout.MeasurePolicy
import net.kernelpanicsoft.archie.gui.layout.Renderer
import net.kernelpanicsoft.archie.gui.layout.Row
import net.kernelpanicsoft.archie.gui.layout.dp
import net.kernelpanicsoft.archie.gui.modifiers.Modifier
import net.kernelpanicsoft.archie.gui.modifiers.input.selectable
import net.kernelpanicsoft.archie.gui.modifiers.sizeIn
import net.kernelpanicsoft.archie.gui.modifiers.position.padding
import net.kernelpanicsoft.archie.gui.modifiers.position.offset
import net.kernelpanicsoft.archie.gui.modifiers.position.zIndex
import net.kernelpanicsoft.archie.gui.nodes.UINode
import net.kernelpanicsoft.archie.gui.theme.LocalTheme
import net.kernelpanicsoft.archie.gui.theme.ThemeVariants
import net.kernelpanicsoft.archie.gui.theme.intrinsicSizeModifier
import net.kernelpanicsoft.archie.gui.util.extension.drawThemeState
import net.kernelpanicsoft.archie.gui.util.extension.invoke
import net.minecraft.network.chat.Component
import net.minecraft.resources.ResourceLocation
import net.minecraft.client.gui.GuiGraphics
import kotlin.time.Duration.Companion.milliseconds

/** Built-in themed texture keys for [Tab]/[TabContainer], matching vanilla tab styles. */
object TabTextures
{
    /** The in-game pause-menu tab style (e.g. Create World screen). */
    const val GAME = "tab_game"
    /** The main-menu tab style. */
    const val MENU = "tab_menu"
}

private const val SELECTED_ELEVATION_PX = 2
private const val DEFAULT_ICON_SPACING = 4
internal const val DEFAULT_CONTENT_SPACING = 6
internal const val DEFAULT_CONTENT_WIDTH = 9 * 18

/** How far [TabPanel]'s and [TabContainerPanel]'s panel is drawn up over the tab row, so the selected tab joins it. */
internal const val TAB_PANEL_OVERLAP = 12

/**
 * Declarative tab bar modeled after the vanilla Create World screen tabs.
 *
 * @param tabs        Ordered list of tab specs to render.
 * @param state       External state holder controlling the selected tab.
 * @param modifier    Modifier applied to the outer container (or scrollable wrapper).
 * @param onTabSelected Callback invoked after a tab becomes selected.
 * @param tabSpacing  Horizontal spacing between neighboring tabs, in pixels.
 * @param scrollable  When true, wraps the tab row in a horizontal [Scrollable] viewport.
 * @param scrollState Optional externally managed [ScrollableState] (only used when [scrollable]).
 * @param contentSpacing Vertical spacing between the tab row and the selected tab content, in pixels.
 * @param contentOverlap How far the selected tab's content is drawn up over the tab row, in pixels.
 *   Taken out of the container's measured height as well, so a centred container is centred on what
 *   is actually drawn.
 * @param onContentTop told, each time the container is measured, how far below its own top the
 *   selected tab's content starts - for lining something up beside the content rather than beside
 *   the tabs.
 *
 * A [scrollable] tab row is only as wide as the selected tab's content, and scrolls when its tabs do
 * not fit - rather than taking all the width it is offered, which would make the container as wide
 * as whatever holds it.
 */
@Composable
fun TabContainer(
    tabs: List<TabSpec>,
    state: TabContainerState = rememberTabContainerState(tabs),
    modifier: Modifier = Modifier,
    onTabSelected: (TabSpec) -> Unit = {},
    tabSpacing: Int = 2,
    scrollable: Boolean = true,
    scrollState: ScrollableState? = null,
    contentSpacing: Int = DEFAULT_CONTENT_SPACING,
    elevateSelected: Boolean = false,
    tabTexture: String = TabTextures.GAME,
    contentOverlap: Int = 0,
    onContentTop: ((Int) -> Unit)? = null,
) {
    state.ensureSelection(tabs)

    if (tabs.isEmpty()) {
        if (scrollable) {
            Scrollable(
                direction = ScrollDirection.HORIZONTAL,
                modifier = modifier,
                state = scrollState ?: rememberScrollableState(),
            ) {}
        }
        return
    }

    val rowContent: @Composable (Modifier) -> Unit = { rowModifier ->
        Row(
            modifier = rowModifier,
            horizontalArrangement = Arrangement.spacedBy(tabSpacing.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            tabs.forEach { tab ->
                Tab(
                    spec = tab,
                    selected = state.isSelected(tab.id),
                    texture = tabTexture,
                    elevateSelected = elevateSelected,
                    onClick = {
                        if (!tab.enabled) return@Tab
                        state.select(tab.id)
                        onTabSelected(tab)
                    },
                )
            }
        }
    }

    TabColumn(
        spacing = contentSpacing - contentOverlap,
        boundRow = scrollable,
        modifier = modifier,
        onContentTop = onContentTop,
    ) {
        if (scrollable) {
            Scrollable(
                direction = ScrollDirection.HORIZONTAL,
                state = scrollState ?: rememberScrollableState(),
            ) {
                rowContent(Modifier.padding(horizontal = 4, vertical = 2))
            }
        } else {
            rowContent(Modifier)
        }

        state.selectedTab(tabs)?.content?.let { content ->
            content()
        }
    }
}

/**
 * The tab row above the selected tab's content, [spacing] apart - negative to draw the content up
 * over the row.
 *
 * Measures the content first so a [boundRow] - a scrolling row, which would otherwise fill all the
 * width it is offered - can be held to the content's width. An unbounded row keeps its natural width.
 * [onContentTop] is told where the content lands.
 */
@Composable
private fun TabColumn(
    spacing: Int,
    boundRow: Boolean,
    modifier: Modifier,
    onContentTop: ((Int) -> Unit)?,
    content: @Composable () -> Unit,
) {
    Layout(
        name = "TabColumn",
        measurePolicy = MeasurePolicy { _, measurables, constraints ->
            val loose = constraints.copy(minWidth = 0, minHeight = 0)
            val body = measurables.getOrNull(1)?.measure(loose)
            val rowMax = if (boundRow && body != null) maxOf(body.width, constraints.minWidth).coerceAtMost(constraints.maxWidth)
                else constraints.maxWidth
            val row = measurables.firstOrNull()?.measure(loose.copy(maxWidth = rowMax))
            val width = maxOf(constraints.minWidth, row?.width ?: 0, body?.width ?: 0)
            val bodyTop = (row?.height ?: 0) + if (body != null && row != null) spacing else 0
            val height = maxOf(constraints.minHeight, bodyTop + (body?.height ?: 0), row?.height ?: 0)
            onContentTop?.invoke(bodyTop)
            MeasureResult(width, height) {
                row?.placeAt(0, 0)
                body?.placeAt(0, bodyTop)
            }
        },
        modifier = modifier,
        content = content,
    )
}

/**
 * DSL overload allowing tabs to be declared inline via [TabContainerScope.tab] without
 * manually building a [TabSpec] list.
 *
 * @param contentWrapper Wraps each tab's content composable, e.g. to add common padding.
 *   Defaults to rendering the content unwrapped.
 * @param builder Declares the tabs, in order, via [TabContainerScope.tab].
 */
@Composable
fun TabContainer(
    modifier: Modifier = Modifier,
    state: TabContainerState? = null,
    onTabSelected: (TabSpec) -> Unit = {},
    tabSpacing: Int = 2,
    scrollable: Boolean = true,
    scrollState: ScrollableState? = null,
    contentSpacing: Int = DEFAULT_CONTENT_SPACING,
    contentWrapper: @Composable ((@Composable (() -> Unit)) -> Unit)? = null,
    elevateSelected: Boolean = false,
    tabTexture: String = TabTextures.GAME,
    builder: TabContainerScope.() -> Unit,
) {
    val scope = remember { TabContainerScope(contentWrapper = contentWrapper ?: { content -> content()}) }
    scope.reset()
    scope.builder()
    val tabs = scope.build()
    val resolvedState = state ?: rememberTabContainerState(tabs)

    TabContainer(
        tabs = tabs,
        state = resolvedState,
        modifier = modifier,
        onTabSelected = onTabSelected,
        tabSpacing = tabSpacing,
        scrollable = scrollable,
        scrollState = scrollState,
        contentSpacing = contentSpacing,
        elevateSelected = elevateSelected,
        tabTexture = tabTexture
    )
}

/**
 * A [TabContainer] whose selected tab content is wrapped in a [Panel] by default, elevated
 * (drawn above neighboring tabs) when selected. Used by [TabContainerPanel].
 *
 * @param contentWrapper Wraps each tab's content inside the [Panel], which is drawn up over the tab
 *   row so the selected tab joins it - see [TabContainer]'s `contentOverlap`.
 * @param builder Declares the tabs, in order, via [TabContainerScope.tab].
 */
@Composable
fun TabPanel(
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
    builder: TabContainerScope.() -> Unit,
) {
    val scope = remember { TabContainerScope(contentWrapper = { content ->
        Panel {
            contentWrapper?.invoke { content() } ?: content()
        }
    }) }
    scope.reset()
    scope.builder()
    val tabs = scope.build()
    val resolvedState = state ?: rememberTabContainerState(tabs)

    TabContainer(
        tabs = tabs,
        state = resolvedState,
        modifier = modifier,
        onTabSelected = onTabSelected,
        tabSpacing = tabSpacing,
        scrollable = scrollable,
        scrollState = scrollState,
        contentSpacing = contentSpacing,
        elevateSelected = elevateSelected,
        tabTexture = tabTexture,
        contentOverlap = TAB_PANEL_OVERLAP,
    )
}

/** Restricts the [TabContainerScope.tab] DSL to its own receiver scope. */
@DslMarker
annotation class TabContainerDsl

/** Receiver scope for the [TabContainer]/[TabPanel] DSL `builder` lambda. */
@TabContainerDsl
class TabContainerScope internal constructor(val contentWrapper: @Composable (@Composable () -> Unit) -> Unit = {it()}) {
    private val specs = mutableListOf<TabSpec>()

    /** Declares a tab with the given [id], [title], and [content]. */
    fun tab(
        id: String,
        title: Component,
        icon: TabIcon? = null,
        enabled: Boolean = true,
        content: @Composable (() -> Unit),
    ) {
        specs += TabSpec(
            id = id,
            title = title,
            icon = icon,
            enabled = enabled,
            content = { contentWrapper(content) },
        )
    }

    /** Declares a tab from a pre-built [TabSpec], bypassing [contentWrapper]. */
    fun tab(spec: TabSpec) {
        specs += spec
    }

    internal fun reset() = specs.clear()

    internal fun build(): List<TabSpec> = specs.toList()
}

/** Data describing a single Create World style tab. */
data class TabSpec(
    val id: String,
    val title: Component,
    val icon: TabIcon? = null,
    val enabled: Boolean = true,
    val content: @Composable (() -> Unit),
)

/** Sprite descriptor used for optional tab icons. */
data class TabIcon(
    val texture: ResourceLocation,
    val uOffset: Float = 0f,
    val vOffset: Float = 0f,
    val regionWidth: Int = 28,
    val regionHeight: Int = 32,
    val textureWidth: Int = 256,
    val textureHeight: Int = 256,
    val displayWidth: Int = regionWidth,
    val displayHeight: Int = regionHeight,
)

/**
 * Tracks which tab id is selected in a [TabContainer]. Create via [rememberTabContainerState].
 */
@Stable
class TabContainerState internal constructor(initialSelectedId: String?) {
    private var selectedId by mutableStateOf(initialSelectedId)

    /** The currently selected tab's id, or `null` if nothing is selected yet. */
    val selectedTabId: String? get() = selectedId

    /** Whether [tabId] is the currently selected tab. */
    fun isSelected(tabId: String): Boolean = selectedId == tabId

    /** Selects the tab with the given [tabId]. */
    fun select(tabId: String) {
        selectedId = tabId
    }

    /**
     * Ensures the selection is valid for [tabs]: falls back to the first enabled tab (or the
     * very first tab, if none are enabled) when there's no selection or the selected id no
     * longer exists/is disabled among [tabs].
     */
    fun ensureSelection(tabs: List<TabSpec>) {
        if (tabs.isEmpty()) {
            selectedId = null
            return
        }
        val current = selectedId
        val active = current?.let { id -> tabs.firstOrNull { it.id == id && it.enabled } }
        if (active != null) return
        selectedId = tabs.firstOrNull { it.enabled }?.id ?: tabs.first().id
    }

    /** The index of the selected tab within [tabs], or -1 if none is selected. */
    fun selectedIndex(tabs: List<TabSpec>): Int =
        tabs.indexOfFirst { it.id == selectedId }

    /** The [TabSpec] currently selected within [tabs], or `null` if none is selected. */
    fun selectedTab(tabs: List<TabSpec>): TabSpec? =
        tabs.firstOrNull { it.id == selectedId }
}

/** Creates and remembers a [TabContainerState], initially selecting [initialSelectedId]. */
@Composable
fun rememberTabContainerState(
    tabs: List<TabSpec>,
    initialSelectedId: String? = tabs.firstOrNull { it.enabled }?.id,
): TabContainerState = remember(initialSelectedId) { TabContainerState(initialSelectedId) }

/**
 * A single clickable tab button, rendering [spec]'s icon/title and switching its themed
 * texture state based on [selected]/hover/press. Used internally by [TabContainer]; use that
 * (or the DSL/[TabPanel] variants) rather than calling this directly in most cases.
 */
@Composable
fun Tab(
	spec: TabSpec,
	selected: Boolean,
	modifier: Modifier = Modifier,
	elevateSelected: Boolean = false,
	enabled: Boolean = spec.enabled,
	texture: String = TabTextures.GAME,
	variant: String = ThemeVariants.DEFAULT,
	iconSpacing: Int = DEFAULT_ICON_SPACING,
	onClick: (TabSpec) -> Unit,
) {
    val theme = LocalTheme.current
    val composableTheme = theme.getComposableTheme(texture)
    val measurePolicy = remember { BoxMeasurePolicy(Alignment.CenterStart) }

    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    val isPressed by interactionSource.collectIsPressedAsState()
    val isFocused by interactionSource.collectIsFocusedAsState()

    val selectableModifier = Modifier.selectable(
        selected = selected,
        enabled = enabled,
        interactionSource = interactionSource,
        onClick = { onClick(spec) },
    )

    val stateKey = WidgetState.resolve(
        composableTheme, variant,
        WidgetState.clicked(selected || isPressed), WidgetState.focused(isHovered || isFocused),
        enabled = enabled,
    )
    val state = composableTheme.getState(stateKey, variant)
    // Eases into/out of the selected elevation instead of snapping, matching Button's own
    // press-offset animation.
    val elevationOffset = animateInt(
        targetValue = if (selected && !elevateSelected) -SELECTED_ELEVATION_PX else 0,
        spec = AnimationSpec(durationMillis = 120.milliseconds),
    )
    val offsetModifier = Modifier
        .zIndex(if (selected && elevateSelected) 1f else 0f)
        .offset(x = 0, y = elevationOffset)
        .padding(horizontal = 10, vertical = 6)
    val sizeModifier = composableTheme.intrinsicSizeModifier()

    Layout(
        name = "Tab",
        measurePolicy = measurePolicy,
        renderer = object : Renderer {
            override fun render(
                node: UINode,
                x: Int,
                y: Int,
                guiGraphics: GuiGraphics,
                mouseX: Int,
                mouseY: Int,
                partialTick: Float,
            ) = guiGraphics {
                node.renderState = stateKey
                drawThemeState(state, x, y, node.width, node.height)
            }
        },
        modifier = selectableModifier.then(sizeModifier).then(offsetModifier).then(modifier),
    ) {
        Row(
            modifier = Modifier,
            horizontalArrangement = Arrangement.spacedBy(iconSpacing.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            spec.icon?.let { icon ->
                Texture(
                    loc = icon.texture,
                    uOffset = icon.uOffset,
                    vOffset = icon.vOffset,
                    u = icon.regionWidth,
                    v = icon.regionHeight,
                    textureWidth = icon.textureWidth,
                    textureHeight = icon.textureHeight,
                    modifier = Modifier.sizeIn(
                        minWidth = icon.displayWidth,
                        minHeight = icon.displayHeight,
                    ),
                )
            }
            Text(
                text = spec.title,
                color = if (selected) theme.darkTextColor else theme.lightTextColor,
                dropShadow = !selected
            )
        }
    }
}
