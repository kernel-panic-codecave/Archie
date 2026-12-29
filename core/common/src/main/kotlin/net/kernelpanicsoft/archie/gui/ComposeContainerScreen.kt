package net.kernelpanicsoft.archie.gui

import androidx.compose.runtime.BroadcastFrameClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.Recomposer
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.snapshots.ObserverHandle
import androidx.compose.runtime.snapshots.Snapshot
import com.mojang.blaze3d.platform.InputConstants
import kotlinx.coroutines.*
import net.kernelpanicsoft.archie.gui.access.DeferredFloatingItems
import net.kernelpanicsoft.archie.gui.access.DeferredSlotHighlights
import net.kernelpanicsoft.archie.gui.access.ScreenOverlayDeferral
import net.kernelpanicsoft.archie.gui.access.SlotHighlightClipProvider
import net.kernelpanicsoft.archie.gui.access.SlotLayerDepthProvider
import net.kernelpanicsoft.archie.gui.blockentity.LocalBlockEntityState
import net.kernelpanicsoft.archie.gui.composables.containers.RootContainer
import net.kernelpanicsoft.archie.gui.focus.collectFocusableChildren
import net.kernelpanicsoft.archie.gui.item.ComposeItemContainerMenu
import net.kernelpanicsoft.archie.gui.item.LocalItemState
import net.kernelpanicsoft.archie.gui.layer.Layer
import net.kernelpanicsoft.archie.gui.layer.LayerStackManager
import net.kernelpanicsoft.archie.gui.layer.LocalLayerManager
import net.kernelpanicsoft.archie.gui.layer.LocalLayerManagerOrNull
import net.kernelpanicsoft.archie.gui.layout.IntCoordinates
import net.kernelpanicsoft.archie.gui.layout.IntRect
import net.kernelpanicsoft.archie.gui.layout.LayoutNode
import net.kernelpanicsoft.archie.gui.layout.pos
import net.kernelpanicsoft.archie.gui.modifiers.Constraints
import net.kernelpanicsoft.archie.gui.modifiers.appearance.tooltipAt
import net.kernelpanicsoft.archie.gui.modifiers.input.PointerEventType
import net.kernelpanicsoft.archie.gui.theme.LocalTheme
import net.kernelpanicsoft.archie.gui.util.extension.invoke
import net.kernelpanicsoft.archie.gui.util.extension.pose
import net.kernelpanicsoft.archie.gui.util.extension.processCharEvent
import net.kernelpanicsoft.archie.gui.util.extension.processDragEvent
import net.kernelpanicsoft.archie.gui.util.extension.processKeyEvent
import net.kernelpanicsoft.archie.gui.util.extension.processPointerEvent
import net.kernelpanicsoft.archie.gui.util.extension.reconcilePointerHover
import net.kernelpanicsoft.archie.gui.util.extension.processScrollEvent
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.components.events.GuiEventListener
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen
import net.minecraft.network.chat.Component
import net.minecraft.world.entity.player.Inventory
import net.minecraft.world.inventory.Slot
import org.lwjgl.glfw.GLFW
import kotlin.coroutines.CoroutineContext

/** Provides the current [ComposeContainerScreen] to any composable in its tree. */
val LocalContainerScreen: ProvidableCompositionLocal<ComposeContainerScreen<*>> =
    compositionLocalOf { throw IllegalStateException("Screen has not been provided") }

/** Provides the current [ComposeContainerMenuBase] to any composable in its tree. */
val LocalContainerMenu: ProvidableCompositionLocal<ComposeContainerMenuBase<*>> =
    compositionLocalOf { throw IllegalStateException("Screen has not been provided") }

/**
 * A container screen made with Compose. Works for block and item menus. Slots are placed with `Slots`, and
 * stay ordinary Minecraft slots.
 *
 * Call [start] when the screen is constructed:
 * ```kotlin
 * class CrateScreen(menu: CrateMenu, inventory: Inventory, title: Component) :
 *     ComposeContainerScreen<CrateMenu>(menu, inventory, title) {
 *     init {
 *         start {
 *             ContainerPanel { Slots("items") }
 *         }
 *     }
 * }
 * ```
 * The base layer is drawn below the slots, and other layers, such as modals, on top.
 *
 * @param T the menu's class
 * @param menu the menu
 * @param playerInventory the player's inventory
 * @param title the title
 * @param asynchronous whether recomposition runs off the main thread. Synchronous is simpler but may stutter.
 */
abstract class ComposeContainerScreen<T : ComposeContainerMenuBase<T>>(
	menu: T, playerInventory: Inventory, title: Component,
    val asynchronous: Boolean = true,
) : AbstractContainerScreen<T>(menu, playerInventory, title),
    CoroutineScope,
    SlotLayerDepthProvider,
    SlotHighlightClipProvider,
    ScreenOverlayDeferral,
    ComposeIdleAware,
    LayerManagerProvider
{
    companion object {
        private const val BASE_LAYER_Z = 100f

        /**
         * The space between layers. It has to be more than the highest thing in a layer, which is the item count of a
         * slot: [SLOT_LAYER_OFFSET] plus the 200 that `GuiGraphics.renderItemDecorations` adds. Otherwise the counts
         * would show through a modal.
         */
        private const val LAYER_Z_STEP = 500f
        private const val SLOT_LAYER_OFFSET = 120f

        /**
         * How far a label is above the base of its layer. Above the slots and their item counts (see [LAYER_Z_STEP]),
         * but below the next layer, so that a modal covers it.
         */
        private const val LABEL_LAYER_OFFSET = 450f

        /** Minecraft's label colour, used by [labelColor] if there's no theme. */
        private const val LABEL_COLOR = 0x404040

        /**
         * How far the slot highlight and the carried item are above the top layer, see [ScreenOverlayDeferral]. Above the
         * slots and their item counts.
         */
        private const val OVERLAY_LAYER_OFFSET = 400f

        /**
         * How far item counts and durability bars may stick out of a slot before [slotClipRect] cuts them off. Clipping by
         * a [Scrollable][net.kernelpanicsoft.archie.gui.composables.containers.Scrollable] has no such margin.
         */
        private const val SLOT_DECORATION_MARGIN = 2

        /** The base Z offset used when rendering the layer at [layerDepth], deepest layers on top. */
        fun layerBaseZ(layerDepth: Int): Float = BASE_LAYER_Z + layerDepth * LAYER_Z_STEP
    }


    private var hasFrameWaiters = false
    private lateinit var clock: BroadcastFrameClock

    // See ComposeScreen's identical fields for why this is captured once and untyped against
    // kotlinx-coroutines-test.
    private val testPump = ComposeTestClockOverride.pump

    // Replaced on every [start], since a cancelled Job can't launch anything. Read through a getter for the
    // same reason: a copy would be out of date after a restart.
    private lateinit var composeScope: CoroutineScope
    final override val coroutineContext: CoroutineContext get() = composeScope.coroutineContext

    final override lateinit var layerManager: LayerStackManager
        private set
    private lateinit var recomposer: Recomposer
    private var recomposeJob: Job? = null

    private var applyScheduled = false
    private lateinit var snapshotHandle: ObserverHandle

    /** The content given to [start], for restarting it in [added]. */
    private var contentFn: (@Composable () -> Unit)? = null

    private var lastMouseX = 0.0
    private var lastMouseY = 0.0

    /** The layer that was on top when [setInitialFocus] was last called. */
    private var lastTopLayer: Layer? = null

    override fun isComposeIdle(): Boolean =
        !applyScheduled && !hasFrameWaiters && recomposeJob?.isActive != true

    /** [titleLabelX]/[titleLabelY] expressed as an absolute-screen [IntCoordinates] pair. */
    var titleLabelPos: IntCoordinates
        get() = IntCoordinates(titleLabelX, titleLabelY)
        set(value) {
            titleLabelX = value.x - leftPos
            titleLabelY = value.y - topPos
        }

    /** [inventoryLabelX]/[inventoryLabelY] expressed as an absolute-screen [IntCoordinates] pair. */
    var inventoryLabelPos: IntCoordinates
        get() = IntCoordinates(inventoryLabelX, inventoryLabelY)
        set(value) {
            inventoryLabelX = value.x - leftPos
            inventoryLabelY = value.y - topPos
        }

    /**
     * Starts Compose with [content] as the base layer. Call it when the screen is constructed. It's called again when
     * the screen is shown after having been closed, see [added].
     */
    protected fun start(content: @Composable () -> Unit) {
        contentFn = content
        composeDisposed = false
        hasFrameWaiters = false
        applyScheduled = false
        clock = BroadcastFrameClock { hasFrameWaiters = true }
        composeScope = CoroutineScope(ComposeTestClockOverride.dispatcher ?: Dispatchers.Default) + clock
        snapshotHandle = Snapshot.registerGlobalWriteObserver {
            if (!applyScheduled) {
                applyScheduled = true
                composeScope.launch {
                    applyScheduled = false
                    Snapshot.sendApplyNotifications()
                }
            }
        }

        recomposer = Recomposer(coroutineContext)
        layerManager = LayerStackManager(recomposer) { layerContent ->
            // Applied to every layer, as each is a composition of its own. See LayerStackManager.screenLocals.
            CompositionLocalProvider(
                LocalContainerScreen provides this,
                LocalVanillaScreen provides this,
                LocalContainerMenu provides menu,
                LocalSlotData provides menu.slotData,
                // At most one of these isn't null, depending on the kind of menu.
                LocalBlockEntityState provides (menu as? ComposeBlockContainerMenu<*, *>)?.blockEntityState,
                LocalItemState provides (menu as? ComposeItemContainerMenu<*>)?.itemState,
                LocalLayerManager provides layerManager,
                LocalLayerManagerOrNull provides layerManager,
            ) {
                // Layers are separate compositions, so pass on the base layer's theme.
                val theme = layerManager.rootTheme
                if (theme != null) {
                    CompositionLocalProvider(LocalTheme provides theme) { layerContent() }
                } else {
                    layerContent()
                }
            }
        }

        AUIScopeManager.scopes += composeScope
        launch { recomposer.runRecomposeAndApplyChanges() }

        layerManager.push { _ ->
            RootContainer {
                content()
            }
        }
    }

    // ── Rendering ─────────────────────────────────────────────────────────

    /** Lays out and draws the layers. When asynchronous, this waits for the last recomposition and starts the next. */
    open fun renderNodes(baseLayer: Boolean, guiGraphics: GuiGraphics, mouseX: Int, mouseY: Int, partialTick: Float) {
        // See ComposeScreen.renderNodes for why this runs first.
        testPump?.invoke()
        if (asynchronous) {
            recomposeJob?.let { job ->
                runBlocking {
                    job.join()
                }
                recomposeJob = null
            }
        } else if (hasFrameWaiters) {
            hasFrameWaiters = false
            clock.sendFrame(System.nanoTime())
        }

        // Layers can be opened and closed on another thread while this runs, so use a snapshot. It has to be mutable,
        // because measuring can change state, and those changes are applied afterwards.
        val layersSnapshot = Snapshot.takeMutableSnapshot()
        try {
            layersSnapshot.enter {
                val layerIndices = if (baseLayer) {
                    if (layerManager.layers.isEmpty()) return@enter
                    0..0
                } else {
                    if (layerManager.layers.size <= 1) return@enter
                    1 until layerManager.layers.size
                }

                for (layerIndex in layerIndices) {
                    val layer = layerManager.layers[layerIndex]
                    val rootNode = layer.rootNode
                    rootNode.measure(Constraints(maxWidth = width, maxHeight = height))
                    rootNode.render(0, 0, guiGraphics, mouseX, mouseY, partialTick, layerBaseZ(layerIndex))
                }

                layerManager.screenSize.let { (width, height) ->
                    imageWidth = width
                    imageHeight = height
                }
                layerManager.screenPos.let { (x, y) ->
                    if (x == 0 && y == 0)
                        return@let
                    leftPos = x
                    topPos = y
                    menu.screenLeftPos = leftPos
                    menu.screenTopPos = topPos
                }
                menu.refreshSlotPositions()

                if (asynchronous && hasFrameWaiters) {
                    hasFrameWaiters = false
                    recomposeJob = composeScope.launch {
                        clock.sendFrame(System.nanoTime())
                    }
                }
            }
            layersSnapshot.apply().check()
        } finally {
            layersSnapshot.dispose()
        }
    }

    override fun render(guiGraphics: GuiGraphics, mouseX: Int, mouseY: Int, partialTick: Float) {
        super.render(guiGraphics, mouseX, mouseY, partialTick)
        reconcileHoverState(mouseX.toDouble(), mouseY.toDouble())
        guiGraphics {

            flush()

            pose {
                translate(leftPos.toFloat(), topPos.toFloat(), layerBaseZ(0) + LABEL_LAYER_OFFSET)
                renderTitleLabel(guiGraphics)
            }

            // The label belongs to the layer that has the player's slots, see PlayerSlots. Draw it here if that's the
            // base layer, or else after the other layers.
            val inventoryLabelDepth = menu.slotData.playerSlotsOwner
            if (inventoryLabelDepth == 0) renderInventoryLabelAt(guiGraphics, 0)
            flush()

            if (layerManager.layers.size > 1)
            {
                renderNodes(false, guiGraphics, mouseX, mouseY, partialTick)
                flush()

                if (inventoryLabelDepth > 0) renderInventoryLabelAt(guiGraphics, inventoryLabelDepth)

                // The slot highlight and carried item that were held back, see ScreenOverlayDeferral. Drawn relative to
                // leftPos and topPos, as Minecraft does.
                pose {
                    translate(
                        leftPos.toFloat(),
                        topPos.toFloat(),
                        layerBaseZ(layerManager.layers.size - 1) + OVERLAY_LAYER_OFFSET,
                    )
                    (this@ComposeContainerScreen as? DeferredSlotHighlights)?.archieDrawDeferredSlotHighlights(guiGraphics)
                    (this@ComposeContainerScreen as? DeferredFloatingItems)?.archieDrawDeferredFloatingItems(guiGraphics)
                }
                flush()
            }
            pose {
                translate(0f, 0f, layerBaseZ(layerManager.layers.size - 1))
                renderTooltip(guiGraphics, mouseX, mouseY)
                // Drawn after all layers. Only the top layer can be under the mouse.
                layerManager.top?.let { top ->
                    tooltipAt(top.rootNode, mouseX, mouseY)?.let {
                        guiGraphics.renderComponentTooltip(font, it, mouseX, mouseY)
                    }
                }
            }
            // Only when a layer was opened or closed, see ComposeScreen.renderNodes.
            if (layerManager.top !== lastTopLayer)
            {
                lastTopLayer = layerManager.top
                clearFocus()
                setInitialFocus()
            }
        }
    }

    override fun isHovering(
        x: Int,
        y: Int,
        width: Int,
        height: Int,
        mouseX: Double,
        mouseY: Double
    ): Boolean
    {
        // Slots are 16x16. Anything else is a check by a subclass, for something in the base layer.
        val slotIndex = if (width == 16 && height == 16) menu.slots.indexOfFirst { it.x == x && it.y == y } else -1

        // A slot can only be used if its layer is on top. That includes the player's slots, which move to the top
        // layer if it asks for them, see PlayerSlots.
        val ownerDepth = if (slotIndex >= 0) menu.slotLayerDepth(slotIndex) else 0
        if (ownerDepth != layerManager.layers.size - 1) return false

        if (slotIndex >= 0) {
            val clip = menu.slotClipBounds(slotIndex)
            if (clip != null) {
                val absX = leftPos + x
                val absY = topPos + y
                val visible = IntRect(absX, absY, absX + width, absY + height).intersect(clip) ?: return false
                return mouseX >= visible.minX - 1 && mouseX < visible.maxX + 1 &&
                    mouseY >= visible.minY - 1 && mouseY < visible.maxY + 1
            }
        }

        return super.isHovering(x, y, width, height, mouseX, mouseY)
    }

    override fun renderBg(guiGraphics: GuiGraphics, partialTick: Float, mouseX: Int, mouseY: Int) {
        renderNodes(true, guiGraphics, mouseX, mouseY, partialTick)
    }

    /**
     * Does nothing. Minecraft calls this without depth testing, right after the slots, so labels couldn't be placed
     * properly. [render] draws them instead, with [renderTitleLabel] and [renderInventoryLabel], each in its own layer.
     */
    override fun renderLabels(guiGraphics: GuiGraphics, mouseX: Int, mouseY: Int) {
    }

    /**
     * The colour of the title and the inventory label. Taken from the screen's
     * [theme][net.kernelpanicsoft.archie.gui.layer.LayerStackManager.rootTheme], or Minecraft's grey if it has none.
     */
    protected open val labelColor: Int
        get() = layerManager.rootTheme?.lightTextColor?.let {
            (it.red shl 16) or (it.green shl 8) or it.blue
        } ?: LABEL_COLOR

    /** Draws the title. Override it to change or hide it. */
    protected open fun renderTitleLabel(guiGraphics: GuiGraphics) {
        guiGraphics.drawString(font, title, titleLabelX, titleLabelY, labelColor, false)
    }

    /** The `"Inventory"` label. See [renderTitleLabel]; positioned by [PlayerSlots], not by this screen. */
    protected open fun renderInventoryLabel(guiGraphics: GuiGraphics) {
        guiGraphics.drawString(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, labelColor, false)
    }

    /** Draws the inventory label in the layer at [layerDepth]. */
    private fun renderInventoryLabelAt(guiGraphics: GuiGraphics, layerDepth: Int) {
        guiGraphics.pose {
            translate(leftPos.toFloat(), topPos.toFloat(), layerBaseZ(layerDepth) + LABEL_LAYER_OFFSET)
            renderInventoryLabel(guiGraphics)
        }
    }

    /** Draws a slot, clipped to the container and any scrollable it's in. */
    override fun renderSlot(guiGraphics: GuiGraphics, slot: Slot) {
        val clip = slotClipRect(slot) ?: return

        guiGraphics.enableScissor(clip.minX, clip.minY, clip.maxX, clip.maxY)
        try {
            super.renderSlot(guiGraphics, slot)
        } finally {
            guiGraphics.disableScissor()
        }
    }

    /**
     * Clips a slot's highlight like [renderSlot] clips the item. Called from a mixin, because Minecraft draws the
     * highlight with a static method.
     */
    override fun slotHighlightClipRect(x: Int, y: Int): IntRect? {
        val slot = menu.slots.firstOrNull { it.x == x && it.y == y } ?: return null
        return slotClipRect(slot)
    }

    override fun slotRenderLayerOffset(slot: Slot): Float? = slotRenderLayerZ(slot)

    /** Only when a layer is open. Otherwise Minecraft can draw them as usual. */
    override fun defersScreenOverlays(): Boolean = layerManager.layers.size > 1

    /** The height a slot is drawn at: above its layer's content and below the next layer. */
    protected open fun slotRenderLayerZ(slot: Slot): Float {
        val slotIndex = menu.slots.indexOf(slot).takeIf { it >= 0 } ?: return layerBaseZ(0) + SLOT_LAYER_OFFSET
        val layerDepth = menu.slotLayerDepth(slotIndex)
        return layerBaseZ(layerDepth) + SLOT_LAYER_OFFSET
    }

    protected open fun slotRenderLayerZ(): Float = layerBaseZ(0) + SLOT_LAYER_OFFSET

    /**
     * The part of [slot] that's visible, in screen coordinates, or `null` if none of it is. Depends on the container's
     * bounds and any [Scrollable][net.kernelpanicsoft.archie.gui.composables.containers.Scrollable] it's in.
     */
    protected open fun slotClipRect(slot: Slot): IntRect? {
        val slotIndex = menu.slots.indexOf(slot).takeIf { it >= 0 }
        // Only slots of the base layer are inside the container. Other layers can place theirs anywhere.
        val containerClip = if (slotIndex == null || menu.slotLayerDepth(slotIndex) == 0)
            IntRect(leftPos, topPos, leftPos + imageWidth, topPos + imageHeight)
        else IntRect(0, 0, width, height)
        val groupClip = slotIndex?.let { menu.slotClipBounds(it) }
        val effectiveClip = groupClip?.let { containerClip.intersect(it) } ?: containerClip

        val slotMinX = leftPos + slot.x
        val slotMinY = topPos + slot.y
        val slotRect = IntRect(slotMinX, slotMinY, slotMinX + 16 + SLOT_DECORATION_MARGIN, slotMinY + 16 + SLOT_DECORATION_MARGIN)

        return effectiveClip.intersect(slotRect)
    }

    private var composeDisposed = false

    /**
     * Restarts Compose if the screen was closed before. Recipe viewers, for example, close a screen and later show the
     * same one again, and it would otherwise only have its slots and title.
     *
     * This isn't done in `init()` because that isn't called every time.
     */
    override fun added() {
        super.added()
        if (composeDisposed) contentFn?.let { start(it) }
    }

    override fun onClose() {
        GLFW.glfwSetCursor(minecraft!!.window.window, 0L)
        super.onClose()
        disposeCompose()
    }

    // Not onClose(), which isn't called when another screen replaces this one. See ComposeScreen.removed().
    override fun removed() {
        super.removed()
        disposeCompose()
    }

    override fun resize(minecraft: Minecraft, width: Int, height: Int)
    {
        super.resize(minecraft, width, height)
    }

    private fun disposeCompose() {
        if (composeDisposed) return
        composeDisposed = true
        recomposeJob?.cancel("GUI closing")
        recomposer.close()
        snapshotHandle.dispose()
        layerManager.layers.forEach { it.dispose() }
        AUIScopeManager.scopes -= composeScope
        composeScope.cancel()
    }

    private fun getTopNode(): LayoutNode? = layerManager.top?.rootNode

    // Makes keyboard and controller navigation work, see ComposeScreen.children().
    override fun children(): List<GuiEventListener> {
        val topNode = getTopNode() ?: return super.children()
        return collectFocusableChildren(topNode)
    }

    override fun mouseClicked(mouseX: Double, mouseY: Double, button: Int): Boolean {
        val topNode = getTopNode() ?: return super.mouseClicked(mouseX, mouseY, button)
        processPointerEvent(topNode, mouseX, mouseY, PointerEventType.GLOBAL_PRESS, button, global = true)
        val event = processPointerEvent(topNode, mouseX, mouseY, PointerEventType.PRESS, button)
        return event.bypassSuper || super.mouseClicked(mouseX, mouseY, button)
    }

    override fun mouseReleased(mouseX: Double, mouseY: Double, button: Int): Boolean {
        val topNode = getTopNode() ?: return super.mouseReleased(mouseX, mouseY, button)
        processPointerEvent(topNode, mouseX, mouseY, PointerEventType.GLOBAL_RELEASE, button, global = true)
        val event = processPointerEvent(topNode, mouseX, mouseY, PointerEventType.RELEASE, button)
        return event.bypassSuper || super.mouseReleased(mouseX, mouseY, button)
    }

    override fun mouseMoved(mouseX: Double, mouseY: Double) {
        val topNode = getTopNode() ?: return super.mouseMoved(mouseX, mouseY)
        processPointerEvent(topNode, mouseX, mouseY, PointerEventType.MOVE)
        reconcileHoverState(mouseX, mouseY)
        super.mouseMoved(mouseX, mouseY)
    }

    /**
     * Sends ENTER and EXIT to nodes the mouse has moved onto or off.
     *
     * Also called every frame, because [mouseMoved] isn't called when the mouse leaves the window, and the last node
     * would stay hovered.
     */
    private fun reconcileHoverState(mouseX: Double, mouseY: Double) {
        val topNode = getTopNode() ?: return
        reconcilePointerHover(topNode, mouseX, mouseY)
        lastMouseX = mouseX
        lastMouseY = mouseY
    }

    override fun mouseScrolled(
        mouseX: Double,
        mouseY: Double,
        scrollX: Double,
        scrollY: Double
    ): Boolean {
        val topNode = getTopNode() ?: return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY)
        processScrollEvent(topNode, mouseX, mouseY, scrollX, scrollY, PointerEventType.GLOBAL_SCROLL, true)
        val event =
            processScrollEvent(topNode, mouseX, mouseY, scrollX, scrollY, PointerEventType.SCROLL)
        return event.bypassSuper || super.mouseScrolled(mouseX, mouseY, scrollX, scrollY)
    }

    override fun mouseDragged(
        mouseX: Double,
        mouseY: Double,
        button: Int,
        dragX: Double,
        dragY: Double
    ): Boolean {
        val topNode =
            getTopNode() ?: return super.mouseDragged(mouseX, mouseY, button, dragX, dragY)
        val event =
            processDragEvent(topNode, mouseX, mouseY, button, dragX, dragY, PointerEventType.DRAG)
        return event.bypassSuper || super.mouseDragged(mouseX, mouseY, button, dragX, dragY)
    }

    override fun keyPressed(keyCode: Int, scanCode: Int, modifiers: Int): Boolean {
        val topNode = getTopNode() ?: return super.keyPressed(keyCode, scanCode, modifiers)
        // Ctrl+Shift+D toggles the debug overlay. Masked, because Caps Lock and Num Lock also set bits in `modifiers`.
        val ctrlShiftMask = GLFW.GLFW_MOD_CONTROL or GLFW.GLFW_MOD_SHIFT
        if (keyCode == InputConstants.KEY_D && (modifiers and ctrlShiftMask) == ctrlShiftMask) {
            topNode.debug = !topNode.debug
        }
        if (topNode.debug && keyCode == InputConstants.KEY_LSHIFT) topNode.extraDebug = true

        val event = processKeyEvent(topNode, keyCode, scanCode, modifiers)
        return event.bypassSuper || super.keyPressed(keyCode, scanCode, modifiers)
    }

    override fun charTyped(codePoint: Char, modifiers: Int): Boolean {
        val topNode = getTopNode() ?: return super.charTyped(codePoint, modifiers)
        val event = processCharEvent(topNode, codePoint, modifiers)
        return event.bypassSuper || super.charTyped(codePoint, modifiers)
    }

    override fun keyReleased(keyCode: Int, scanCode: Int, modifiers: Int): Boolean {
        val baseNode = layerManager.layers.firstOrNull()?.rootNode
        if (baseNode != null && baseNode.debug && keyCode == InputConstants.KEY_LSHIFT) {
            baseNode.extraDebug = false
        }
        return super.keyReleased(keyCode, scanCode, modifiers)
    }
}