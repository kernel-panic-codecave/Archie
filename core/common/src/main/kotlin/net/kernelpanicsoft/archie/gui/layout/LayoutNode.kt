package net.kernelpanicsoft.archie.gui.layout

import net.kernelpanicsoft.archie.gui.ComposeContainerScreen
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.network.chat.Component
import net.kernelpanicsoft.archie.gui.modifiers.*
import net.kernelpanicsoft.archie.gui.modifiers.position.MarginModifier
import net.kernelpanicsoft.archie.gui.modifiers.position.ZIndexModifier
import net.kernelpanicsoft.archie.gui.modifiers.DebugModifier
import net.kernelpanicsoft.archie.gui.modifiers.position.PaddingModifier
import net.kernelpanicsoft.archie.gui.nodes.UINode
import net.kernelpanicsoft.archie.gui.util.extension.drawRectOutline
import kotlin.reflect.KClass

// ARGB debug overlay colours
private const val COMPONENT_OUTLINE = 0xFF00FFFF.toInt()
private const val DEBUG_OUTLINE     = 0xFF000000.toInt()
private const val DEBUG_FILL        = 0xA7000000.toInt()
private const val DEBUG_TEXT        = 0xFFFFFFFF.toInt()
private const val OUTSET_FILL       = 0x80800080.toInt()
private const val INSET_FILL        = 0x80FF0000.toInt()
private const val LINE_SPACING      = 2
private const val COLUMN_SPACING    = 6

/**
 * The concrete node type that forms Archie's UI scene graph.
 *
 * Every composable in the Archie GUI framework ultimately creates one [LayoutNode].
 * It handles measurement, draw-chain rendering (including [DrawModifier] wrapping),
 * z-index sorting, input hit-testing, and the Ctrl+Shift+D debug overlay.
 *
 * Do not instantiate directly — use [Layout] and higher-level composables instead.
 *
 * @param nodeName A human-readable label shown in the debug overlay for this node.
 */
class LayoutNode(
    private val nodeName: String = "LayoutNode",
) : Measurable, Placeable, UINode, MeasureScope {

    override var measurePolicy: MeasurePolicy = ChildMeasurePolicy
    override var renderer: Renderer = EmptyRenderer

    /** Mutable list of child LayoutNodes managed by the Compose applier. */
    val children = mutableListOf<LayoutNode>()

    var layer: Int = 0
        get() = parent?.layer ?: field
        set(value) = parent?.let { it.layer = value } ?: run { field = value }

    private var childrenAscendingZCache: List<LayoutNode>? = null
    private var childrenDescendingZCache: List<LayoutNode>? = null

    /** This node's human-readable label, as shown in the debug overlay and used by [findNode]/[findAllNodes]. */
    val name: String get() = nodeName

    /** Recursively searches this subtree for a descendant node whose [nodeName] equals [name]. */
    fun findNode(name: String): LayoutNode? {
        val snapshot = children.toList()
        return snapshot.find { it.nodeName == name } ?: snapshot.firstNotNullOfOrNull { it.findNode(name) }
    }

    /** Recursively searches this subtree for every descendant node whose [nodeName] equals [name], in depth-first order. */
    fun findAllNodes(name: String): List<LayoutNode> = children.toList().flatMap { child ->
        if (child.nodeName == name) listOf(child) + child.findAllNodes(name) else child.findAllNodes(name)
    }

    /** This subtree (this node plus every descendant), in depth-first pre-order. */
    fun flatten(): List<LayoutNode> = listOf(this) + children.toList().flatMap { it.flatten() }

    override var modifier: Modifier = Modifier
        set(value) {
            val previousZ = zIndex
            field = value
            // Rebuild processed-modifier map (merged by type)
            processedModifier = modifier.foldIn(mutableMapOf()) { acc, element ->
                val existing = acc[element::class]
                acc[element::class] = existing?.unsafeMergeWith(element) ?: element
                acc
            }
            drawModifiers = modifier.foldIn(mutableListOf()) { acc, element ->
                if (element is DrawModifier) acc.add(element)
                acc
            }
            layoutChangingModifiers = modifier.foldIn(mutableListOf()) { acc, element ->
                if (element is LayoutChangingModifier) acc.add(element)
                acc
            }

            if (previousZ != zIndex) {
                parent?.invalidateChildrenZCache()
            }
        }

    /** Processed modifier map keyed by element type for O(1) lookup. */
    var processedModifier = mapOf<KClass<out Modifier.Element<*>>, Modifier.Element<*>>()
        private set

    /** Ordered list of [DrawModifier]s extracted from [modifier]. */
    var drawModifiers: List<DrawModifier> = emptyList()
        private set

    /** Ordered list of [LayoutChangingModifier]s extracted from [modifier]. */
    var layoutChangingModifiers: List<LayoutChangingModifier> = emptyList()
        private set

    /** Retrieves the merged [Modifier.Element] of type [T] from [processedModifier], or `null`. */
    inline fun <reified T : Modifier.Element<T>> get(): T? = processedModifier[T::class] as? T

    /** The parent [LayoutNode] in the scene graph, or `null` for root nodes. */
    var parent: LayoutNode? = null

    override var width: Int = 0
    override var height: Int = 0
    override var x: Int = 0
    override var y: Int = 0
    override var renderState: String? = null

    /** The effective z-index for this node, used for draw and input ordering. */
    val zIndex: Float get() = get<ZIndexModifier>()?.zIndex ?: 0f

    /** Whether this node clips its subtree's hit-testing to its own bounds - see [ClipToBoundsModifier]. */
    val clipsToBounds: Boolean get() = get<ClipToBoundsModifier>() != null

    /** This node's absolute z-depth, combining its [layer]'s base z with all ancestor [zIndex]es. */
//    val effectiveZ: Float get() = effectiveZ(ComposeContainerScreen.layerBaseZ(layer))

    /** Computes the maximum effective z-depth in this subtree, adding [layerOffset]. */
    fun getMaxZ(layerOffset: Float): Float {
        val myZ = effectiveZ(layerOffset)
        return maxOf(myZ, children.toList().maxOfOrNull { it.getMaxZ(layerOffset) } ?: myZ)
    }

    internal fun invalidateChildrenZCache() {
        childrenAscendingZCache = null
        childrenDescendingZCache = null
    }

    internal fun childrenAscendingZ(): List<LayoutNode> {
        val cached = childrenAscendingZCache
        if (cached != null) return cached
        return children.toList().sortedBy { it.zIndex }.also { sorted ->
            childrenAscendingZCache = sorted
            childrenDescendingZCache = sorted.asReversed()
        }
    }

    internal fun childrenDescendingZ(): List<LayoutNode> {
        val cached = childrenDescendingZCache
        if (cached != null) return cached
        return children.toList().sortedByDescending { it.zIndex }.also { sorted ->
            childrenDescendingZCache = sorted
            childrenAscendingZCache = sorted.asReversed()
        }
    }

    private fun effectiveZ(layerOffset: Float): Float =
        (parent?.effectiveZ(layerOffset) ?: layerOffset) + zIndex

    /**
     * Absolute on-screen coordinates, accumulating parent offsets up the scene graph.
     */
    val absoluteCoords: IntCoordinates
        get() {
            var coords = IntCoordinates(x, y)
            var p = parent
            while (p != null) { coords += IntCoordinates(p.x, p.y); p = p.parent }
            return coords
        }

    /** The topmost ancestor [LayoutNode] (the root of this subtree). */
    val rootNode: LayoutNode get() = parent?.rootNode ?: this

    /**
     * Whether this node is still attached to the tree rooted at [root].
     *
     * Compose's applier clears [parent] when it removes a node (see
     * [net.kernelpanicsoft.archie.gui.nodes.LayoutNodeApplier.remove]), so a detached node's
     * [rootNode] walk terminates at itself instead of reaching the real root. Anything holding a
     * node across recompositions has to check this before trusting its geometry: a detached node
     * is never measured or placed again, so its width/height/position are frozen at whatever they
     * were when it was dropped.
     */
    fun isAttachedTo(root: LayoutNode): Boolean = rootNode === root

    /**
     * Whether the pointer was inside this node's bounds as of the last hover reconciliation.
     *
     * Hover is per-node *state*, not a single event some node gets to claim: several nodes can
     * legitimately change hover status in one reconciliation (a node and the ancestor containing
     * it, or two cells the cursor swept across), and a node that misses its EXIT stays visibly
     * hovered forever. Tracked here so reconciliation compares against what each node last
     * reported rather than against the previous cursor position - the latter cannot see content
     * that moved *under* a stationary cursor, which is every scroll, filter and layout change.
     */
    internal var isPointerInside: Boolean = false

    /**
     * Whether the debug overlay is active. Setting this on a child propagates to the root.
     */
    var debug: Boolean = false
        get() = parent?.debug ?: field
        set(value) = parent?.let { it.debug = value } ?: run { field = value }

    /**
     * Whether the extended modifier info is shown in the debug overlay. Setting this propagates to the root.
     */
    var extraDebug: Boolean = false
        get() = parent?.extraDebug ?: field
        set(value) = parent?.let { it.extraDebug = value } ?: run { field = value }

    // ── Measurement ───────────────────────────────────────────────────────

    override fun measure(constraints: Constraints): Placeable {
        // Snapshot once - Compose's Recomposer applies structural changes (LayoutNodeApplier
        // insert/remove/move) from its own recompose+apply coroutine, which isn't necessarily
        // synchronized with whatever thread is measuring, so iterating the live `children` list
        // directly here (as this used to) could throw ConcurrentModificationException if a
        // recomposition mutates it mid-measure.
        val childrenSnapshot = children.toList()

        // Collect outset (margin) from children
        val outset = childrenSnapshot.fold(listOf<MarginModifier>()) { acc, child ->
            acc + child.modifier.getAll<MarginModifier>()
        }
        val horizontal = outset.sumOf { it.horizontal }
        val vertical   = outset.sumOf { it.vertical }

        val innerConstraints = layoutChangingModifiers.fold(constraints) { c, m -> m.modifyInnerConstraints(c) }
        val result = measurePolicy.measure(this, childrenSnapshot, innerConstraints)

        // Account for padding inset
        val inset = get<PaddingModifier>()
        val insetH = inset?.horizontal ?: 0
        val insetV = inset?.vertical   ?: 0

        val newWidth  = result.width  + horizontal + insetH
        val newHeight = result.height + vertical   + insetV

        if (width != newWidth || height != newHeight) {
            get<OnSizeChangedModifier>()?.onSizeChanged?.invoke(Size(newWidth, newHeight))
        }
        width  = newWidth
        height = newHeight

        val layoutConstraints = layoutChangingModifiers.fold(constraints) { c, m ->
            m.modifyLayoutConstraints(IntSize(newWidth, newHeight), c)
        }
        width  = width.coerceIn(layoutConstraints.minWidth..layoutConstraints.maxWidth)
        height = height.coerceIn(layoutConstraints.minHeight..layoutConstraints.maxHeight)

        result.placer.placeChildren()

        return object : Placeable by this {
            override var width:  Int = this@LayoutNode.width
            override var height: Int = this@LayoutNode.height
        }
    }

    override fun placeAt(x: Int, y: Int) {
        val offset = layoutChangingModifiers.fold(IntOffset(x, y)) { acc, m -> m.modifyPosition(acc) }
        this.x = offset.x
        this.y = offset.y
        get<OnGloballyPositionedModifier>()?.onGloballyPositioned?.invoke(absoluteCoords)
    }

    // ── Rendering ─────────────────────────────────────────────────────────

    override fun render(x: Int, y: Int, guiGraphics: GuiGraphics, mouseX: Int, mouseY: Int, partialTick: Float) {
        render(x, y, guiGraphics, mouseX, mouseY, partialTick, 0f)
    }

    /**
     * Renders this node and its entire subtree, with z-index translation, draw-modifier
     * wrapping, and the optional debug overlay.
     */
    fun render(x: Int, y: Int, guiGraphics: GuiGraphics, mouseX: Int, mouseY: Int, partialTick: Float, zOffset: Float) {
        if (parent == null) {
            guiGraphics.pose().pushPose()
            guiGraphics.pose().translate(0.0, 0.0, zOffset.toDouble())
            renderRecursive(x, y, guiGraphics, mouseX, mouseY, partialTick, zOffset)

            if (rootNode.debug) {
                guiGraphics.pose().pushPose()
                guiGraphics.pose().translate(0.0, 0.0, 1000.0 + zOffset)
                renderDebug(x, y, guiGraphics, mouseX, mouseY, partialTick, zOffset)
                guiGraphics.pose().popPose()
            }

            guiGraphics.pose().popPose()
        }
    }

    private fun renderRecursive(x: Int, y: Int, guiGraphics: GuiGraphics, mouseX: Int, mouseY: Int, partialTick: Float, zOffset: Float) {
        val dx = this.x + x
        val dy = this.y + y

        guiGraphics.pose().pushPose()
        guiGraphics.pose().translate(0.0, 0.0, zIndex.toDouble())

        // Build the draw chain from innermost (content) outward through DrawModifiers
        val contentDrawer: () -> Unit = {
            renderer.render(this, dx, dy, guiGraphics, mouseX, mouseY, partialTick)
            childrenAscendingZ().forEach { it.renderRecursive(dx, dy, guiGraphics, mouseX, mouseY, partialTick, zOffset) }
            renderer.renderAfterChildren(this, dx, dy, guiGraphics, mouseX, mouseY, partialTick)
        }

        val drawChain = drawModifiers.reversed().fold(contentDrawer) { acc, mod ->
            {
                val scope = object : ContentDrawScope {
                    override val guiGraphics = guiGraphics
                    override val width  = this@LayoutNode.width
                    override val height = this@LayoutNode.height
                    override val x      = dx
                    override val y      = dy
                    override fun drawContent() = acc()
                }
                with(mod) { scope.draw() }
            }
        }
        drawChain()

        guiGraphics.pose().popPose()
    }

    // ── Debug overlay ─────────────────────────────────────────────────────

    private fun renderDebug(
        x: Int,
        y: Int,
        guiGraphics: GuiGraphics,
        mouseX: Int,
        mouseY: Int,
        partialTick: Float,
        zOffset: Float
    ) {
        val dx = this.x + x
        val dy = this.y + y

        val hoveredChildren = children.toList().filter { it.isBounded(mouseX, mouseY) }
        if (hoveredChildren.isNotEmpty()) {
            hoveredChildren.forEach { it.renderDebug(dx, dy, guiGraphics, mouseX, mouseY, partialTick, zOffset) }
            return
        }
        if (!isBounded(mouseX, mouseY)) return

        guiGraphics.drawRectOutline(dx, dy, width, height, COMPONENT_OUTLINE)

        // Margin (outset) visualisation
        (processedModifier[MarginModifier::class] as? MarginModifier)?.let { mod ->
            with(mod.margin) {
                if (top    != 0) guiGraphics.fill(dx, dy - top, dx + width, dy, OUTSET_FILL)
                if (bottom != 0) guiGraphics.fill(dx, dy + height, dx + width, dy + height + bottom, OUTSET_FILL)
                if (left   != 0) guiGraphics.fill(dx - left, dy, dx, dy + height, OUTSET_FILL)
                if (right  != 0) guiGraphics.fill(dx + width, dy, dx + width + right, dy + height, OUTSET_FILL)
            }
        }

        // Padding (inset) visualisation
        (processedModifier[PaddingModifier::class] as? PaddingModifier)?.let { mod ->
            with(mod.padding) {
                if (top    != 0) guiGraphics.fill(dx + left, dy, dx + width - right, dy + top, INSET_FILL)
                if (bottom != 0) guiGraphics.fill(dx + left, dy + height - bottom, dx + width - right, dy + height, INSET_FILL)
                if (left   != 0) guiGraphics.fill(dx, dy + top, dx + left, dy + height - bottom, INSET_FILL)
                if (right  != 0) guiGraphics.fill(dx + width - right, dy + top, dx + width, dy + height - bottom, INSET_FILL)
            }
        }

        // Tooltip panel
        val font = Minecraft.getInstance().font
        var tooltipY = dy + height + 1

        val debugLines: List<List<Component>> = buildList {
            add(listOf(Component.literal(nodeName)))
            add(listOf(
                Component.literal("X:").apply { append(Component.literal("$dx").withColor(0x00FFFF)); append(", Y:"); append(Component.literal("$dy").withColor(0x32CD32)); append(", Z:"); append(Component.literal("${effectiveZ(zOffset)}").withColor(0xFF66FF)) },
                Component.literal("W:").apply { append(Component.literal("$width").withColor(0xFFA500)); append(", H:"); append(Component.literal("$height").withColor(0x87CEEB)); append(", L:"); append(Component.literal("$layer").withColor(0x87CEEB)) },
            ))
            if (extraDebug) {
                val mods = mutableListOf<Component>()
                modifier.all { mod ->
                    if (mod is DebugModifier) mods.addAll(0, mod.toComponents())
                    else mods.add(mod.toComponent())
                    true
                }
                if (mods.isNotEmpty()) {
                    add(listOf(Component.literal("Modifiers:")))
                    mods.forEach { add(listOf(it)) }
                }
            }
        }

        val lineWidths  = debugLines.map { line -> line.sumOf { font.width(it) } + (line.size - 1) * COLUMN_SPACING }
        val maxLineWidth = (lineWidths.maxOrNull() ?: 0) + 4
        val panelHeight  = debugLines.size * (font.lineHeight + LINE_SPACING) - LINE_SPACING + 2

        if (tooltipY + panelHeight > guiGraphics.guiHeight()) tooltipY -= height + panelHeight + 2

        guiGraphics.drawRectOutline(dx + 1, tooltipY, maxLineWidth, panelHeight, DEBUG_OUTLINE)
        guiGraphics.fill(dx + 1, tooltipY, dx + 1 + maxLineWidth, tooltipY + panelHeight, DEBUG_FILL)

        debugLines.forEachIndexed { row, line ->
            var colX = dx + 3
            val textY = tooltipY + row * (font.lineHeight + LINE_SPACING) + 1
            line.forEachIndexed { col, text ->
                guiGraphics.drawString(font, text, colX, textY, DEBUG_TEXT)
                if (col < line.size - 1) colX += font.width(text) + COLUMN_SPACING
            }
        }
    }

    // ── Hit testing ───────────────────────────────────────────────────────

    /** `true` when ([mouseX], [mouseY]) falls within this node's own absolute screen bounds, ignoring any clip. */
    private fun containsPoint(mouseX: Int, mouseY: Int): Boolean {
        val (ax, ay) = absoluteCoords
        return mouseX in ax until (ax + width) && mouseY in ay until (ay + height)
    }

    /**
     * Returns `true` if ([mouseX], [mouseY]) falls within this node's absolute screen bounds *and*
     * within those of every clipping ancestor - see [ClipToBoundsModifier].
     *
     * The ancestor walk is what keeps hit-testing honest inside a scroller: a scissor hides a
     * scrolled-off child's pixels but leaves it at real coordinates, typically over whatever sits
     * below the viewport, so testing self bounds alone would let an invisible node take a click
     * (and a press consumes the event, so the visible target never sees it).
     */
    fun isBounded(mouseX: Int, mouseY: Int): Boolean {
        if (!containsPoint(mouseX, mouseY)) return false
        var ancestor = parent
        while (ancestor != null) {
            if (ancestor.clipsToBounds && !ancestor.containsPoint(mouseX, mouseY)) return false
            ancestor = ancestor.parent
        }
        return true
    }

    override fun toString() = children.toList().run { if (isNotEmpty()) joinToString(prefix = "$nodeName {\n", separator = "\n", postfix = "\n}") { "\t$it" } else "$nodeName()" }

    internal companion object {
        val ChildMeasurePolicy = MeasurePolicy { _, measurables, constraints ->
            val placeables = measurables.map { it.measure(constraints) }
            MeasureResult(
                placeables.maxOfOrNull { it.width }  ?: 0,
                placeables.maxOfOrNull { it.height } ?: 0,
            ) { placeables.forEach { it.placeAt(0, 0) } }
        }
    }
}

/** A [Renderer] that performs no drawing — the default for layout-only nodes. */
val EmptyRenderer = object : Renderer {}
