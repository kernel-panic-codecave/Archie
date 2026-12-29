package net.kernelpanicsoft.archie.gui

import androidx.compose.runtime.*
import androidx.compose.runtime.snapshots.Snapshot
import com.mojang.blaze3d.platform.InputConstants
import kotlinx.coroutines.*
import net.kernelpanicsoft.archie.gui.focus.collectFocusableChildren
import net.kernelpanicsoft.archie.gui.layer.Layer
import net.kernelpanicsoft.archie.gui.layer.LayerStackManager
import net.kernelpanicsoft.archie.gui.layer.LocalLayerManager
import net.kernelpanicsoft.archie.gui.layer.LocalLayerManagerOrNull
import net.kernelpanicsoft.archie.gui.layout.*
import net.kernelpanicsoft.archie.gui.theme.LocalTheme
import net.kernelpanicsoft.archie.gui.modifiers.Constraints
import net.kernelpanicsoft.archie.gui.modifiers.Modifier
import net.kernelpanicsoft.archie.gui.modifiers.fillMaxSize
import net.kernelpanicsoft.archie.gui.modifiers.appearance.tooltipAt
import net.kernelpanicsoft.archie.gui.modifiers.input.PointerEventType
import net.kernelpanicsoft.archie.gui.util.extension.processCharEvent
import net.kernelpanicsoft.archie.gui.util.extension.processDragEvent
import net.kernelpanicsoft.archie.gui.util.extension.processKeyEvent
import net.kernelpanicsoft.archie.gui.util.extension.processPointerEvent
import net.kernelpanicsoft.archie.gui.util.extension.reconcilePointerHover
import net.kernelpanicsoft.archie.gui.util.extension.processScrollEvent
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.components.events.GuiEventListener
import net.minecraft.client.gui.screens.Screen
import net.minecraft.network.chat.Component
import org.lwjgl.glfw.GLFW
import kotlin.coroutines.CoroutineContext

/** Provides the current [ComposeScreen] to any composable in its tree. */
val LocalScreen: ProvidableCompositionLocal<ComposeScreen> =
    compositionLocalOf { throw IllegalStateException("Screen has not been provided") }

/** The current [Screen], of either kind. Use it to set or clear Minecraft's focus from a widget. */
val LocalVanillaScreen: ProvidableCompositionLocal<Screen> =
    compositionLocalOf { throw IllegalStateException("Screen has not been provided") }

/** A screen that can tell whether it has finished recomposing. Tests wait for this before checking the result. */
interface ComposeIdleAware {
    /** `true` when there is no snapshot-write notification, frame request, or recompose job pending. */
    fun isComposeIdle(): Boolean
}

/** A screen that has a [LayerStackManager]. */
interface LayerManagerProvider
{
    /** The layer stack owned by this host. */
    val layerManager: LayerStackManager
}

/**
 * Lets client tests replace the clock of [ComposeScreen]s, so that delays and animations don't depend on real time.
 * `null` outside of tests.
 *
 * It must not use anything from `kotlinx-coroutines-test`, which isn't there in a normal game, while every screen
 * loads this class.
 */
object ComposeTestClockOverride {
    /** The dispatcher to back new [ComposeScreen]s' coroutine scope with, in place of [kotlinx.coroutines.Dispatchers.Default]. */
    @Volatile
    var dispatcher: CoroutineDispatcher? = null

    /** Runs all outstanding work. Every open [ComposeScreen] calls it once a frame. Set together with [dispatcher]. */
    @Volatile
    var pump: (() -> Unit)? = null
}

/**
 * A screen made with Compose. Call [start] in [init]:
 * ```kotlin
 * class HelloScreen : ComposeScreen(Component.literal("Hello")) {
 *     override fun init() {
 *         super.init()
 *         start {
 *             Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
 *                 Text(Component.literal("Hello!"))
 *             }
 *         }
 *     }
 * }
 * ```
 *
 * @param title the title
 * @param asynchronous whether recomposition runs off the main thread. Synchronous is simpler but may stutter.
 */
abstract class ComposeScreen(
    title: Component,
    val asynchronous: Boolean = true,
) : Screen(title), CoroutineScope, ComposeIdleAware, LayerManagerProvider {

    private var hasFrameWaiters = false
    private val clock = BroadcastFrameClock { hasFrameWaiters = true }

    // Kept, so that this screen isn't affected if the next test changes it while this one is closing.
    private val testPump = ComposeTestClockOverride.pump

    private val composeScope = CoroutineScope(ComposeTestClockOverride.dispatcher ?: Dispatchers.Default) + clock
    final override val coroutineContext: CoroutineContext = composeScope.coroutineContext

    final override lateinit var layerManager: LayerStackManager
        private set
    private lateinit var recomposer: Recomposer
    private var recomposeJob: Job? = null

    private var applyScheduled = false
    private val snapshotHandle = Snapshot.registerGlobalWriteObserver {
        if (!applyScheduled) {
            applyScheduled = true
            composeScope.launch {
                applyScheduled = false
                Snapshot.sendApplyNotifications()
            }
        }
    }

    // Not 0, or a node in the top left corner would seem to be hovered already and get no ENTER.
    private var lastMouseX = Double.NEGATIVE_INFINITY
    private var lastMouseY = Double.NEGATIVE_INFINITY

    /** The layer that was on top when [setInitialFocus] was last called. */
    private var lastTopLayer: Layer? = null

    // Don't use recomposeJob for this: it's done once the frame has been sent, which can be before the
    // recomposition it causes has been applied.
    override fun isComposeIdle(): Boolean = !recomposer.hasPendingWork

    /**
     * Starts Compose with [content] as the base layer. Call it once in [init]. Calling it again replaces the content.
     */
    protected fun start(content: @Composable () -> Unit) {
        recomposer = Recomposer(coroutineContext)
        layerManager = LayerStackManager(recomposer) { layerContent ->
            // Applied to every layer, as each is a composition of its own. See LayerStackManager.screenLocals.
            CompositionLocalProvider(
                LocalScreen provides this,
                LocalVanillaScreen provides this,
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
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                content()
            }
        }
    }

    // ── Rendering ─────────────────────────────────────────────────────────

    /** Lays out and draws the layers. When asynchronous, this waits for the last recomposition and starts the next. */
    open fun renderNodes(guiGraphics: GuiGraphics, mouseX: Int, mouseY: Int, partialTick: Float) {
        // In a test nothing runs by itself, so do all outstanding work here. See ComposeTestClockOverride.
        testPump?.invoke()
        if (asynchronous) {
            recomposeJob?.let { runBlocking { it.join() } }
            recomposeJob = null
        } else if (hasFrameWaiters) {
            hasFrameWaiters = false
            clock.sendFrame(System.nanoTime())
        }

        val layersSnapshot = Snapshot.takeMutableSnapshot()
        try {
            layersSnapshot.enter {
                var zOffset = 0f
                for (layer in layerManager.layers) {
                    val root = layer.rootNode
                    root.measure(Constraints(maxWidth = width, maxHeight = height))
                    root.render(0, 0, guiGraphics, mouseX, mouseY, partialTick, zOffset)
                    zOffset = root.getMaxZ(zOffset) + 10f
                }
            }
            layersSnapshot.apply().check()
        } finally {
            layersSnapshot.dispose()
        }

        if (asynchronous && hasFrameWaiters) {
            hasFrameWaiters = false
            recomposeJob = composeScope.launch { clock.sendFrame(System.nanoTime()) }
        }

        // Only when a layer was opened or closed: setInitialFocus() moves on to the next widget each time it's
        // called. Clear the focus first, or a widget behind a modal would keep it.
        if (layerManager.top !== lastTopLayer) {
            lastTopLayer = layerManager.top
            clearFocus()
            setInitialFocus()
        }
    }

    override fun render(guiGraphics: GuiGraphics, mouseX: Int, mouseY: Int, partialTick: Float) {
        reconcileHoverState(mouseX.toDouble(), mouseY.toDouble())
        super.render(guiGraphics, mouseX, mouseY, partialTick)
        renderNodes(guiGraphics, mouseX, mouseY, partialTick)
        // Drawn after all layers. Only the top layer can be under the mouse.
        topNode()?.let { top ->
            tooltipAt(top, mouseX, mouseY)?.let {
                guiGraphics.renderComponentTooltip(font, it, mouseX, mouseY)
            }
        }
    }

    // ── Lifecycle ─────────────────────────────────────────────────────────

    private var composeDisposed = false

    override fun onClose() {
        GLFW.glfwSetCursor(minecraft!!.window.window, 0L)
        super.onClose()
        disposeCompose()
    }

    // Not onClose(), which isn't called when another screen replaces this one. Compose would then keep running
    // in the background, and could crash the next screen.
    override fun removed() {
        super.removed()
        disposeCompose()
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

    // ── Input ─────────────────────────────────────────────────────────────

    private fun topNode() = layerManager.top?.rootNode

    // Minecraft's focus and keyboard navigation work on children(), so this is all it takes to make them work
    // here. Controller mods use it as well. Only the top layer, so that focus stays within a modal.
    override fun children(): List<GuiEventListener> {
        val top = topNode() ?: return super.children()
        return collectFocusableChildren(top)
    }

    override fun mouseClicked(mouseX: Double, mouseY: Double, button: Int): Boolean {
        val top = topNode() ?: return super.mouseClicked(mouseX, mouseY, button)
        processPointerEvent(top, mouseX, mouseY, PointerEventType.GLOBAL_PRESS, button, global = true)
        val event = processPointerEvent(top, mouseX, mouseY, PointerEventType.PRESS, button)
        return event.bypassSuper || super.mouseClicked(mouseX, mouseY, button)
    }

    override fun mouseReleased(mouseX: Double, mouseY: Double, button: Int): Boolean {
        val top = topNode() ?: return super.mouseReleased(mouseX, mouseY, button)
        processPointerEvent(top, mouseX, mouseY, PointerEventType.GLOBAL_RELEASE, button, global = true)
        val event = processPointerEvent(top, mouseX, mouseY, PointerEventType.RELEASE, button)
        return event.bypassSuper || super.mouseReleased(mouseX, mouseY, button)
    }

    override fun mouseMoved(mouseX: Double, mouseY: Double) {
        val top = topNode() ?: return super.mouseMoved(mouseX, mouseY)
        processPointerEvent(top, mouseX, mouseY, PointerEventType.MOVE)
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
        val top = topNode() ?: return
        reconcilePointerHover(top, mouseX, mouseY)
        lastMouseX = mouseX; lastMouseY = mouseY
    }

    override fun mouseScrolled(mouseX: Double, mouseY: Double, scrollX: Double, scrollY: Double): Boolean {
        val top = topNode() ?: return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY)
        processScrollEvent(top, mouseX, mouseY, scrollX, scrollY, PointerEventType.GLOBAL_SCROLL, global = true)
        val event = processScrollEvent(top, mouseX, mouseY, scrollX, scrollY, PointerEventType.SCROLL)
        return event.bypassSuper || super.mouseScrolled(mouseX, mouseY, scrollX, scrollY)
    }

    override fun mouseDragged(mouseX: Double, mouseY: Double, button: Int, dragX: Double, dragY: Double): Boolean {
        val top = topNode() ?: return super.mouseDragged(mouseX, mouseY, button, dragX, dragY)
        val event = processDragEvent(top, mouseX, mouseY, button, dragX, dragY, PointerEventType.DRAG)
        return event.bypassSuper || super.mouseDragged(mouseX, mouseY, button, dragX, dragY)
    }

    override fun keyPressed(keyCode: Int, scanCode: Int, modifiers: Int): Boolean {
        val top  = topNode() ?: return super.keyPressed(keyCode, scanCode, modifiers)
        val base = layerManager.layers.firstOrNull()?.rootNode
        if (base != null) {
            // Ctrl+Shift+D toggles the debug overlay, as in ComposeContainerScreen. Masked rather than
            // compared outright: Caps Lock and Num Lock set bits of their own in `modifiers`.
            val ctrlShiftMask = GLFW.GLFW_MOD_CONTROL or GLFW.GLFW_MOD_SHIFT
            if (keyCode == InputConstants.KEY_D && (modifiers and ctrlShiftMask) == ctrlShiftMask) base.debug = !base.debug
            if (base.debug && keyCode == InputConstants.KEY_LSHIFT) base.extraDebug = true
        }
        val event = processKeyEvent(top, keyCode, scanCode, modifiers)
        return event.bypassSuper || super.keyPressed(keyCode, scanCode, modifiers)
    }

    override fun keyReleased(keyCode: Int, scanCode: Int, modifiers: Int): Boolean {
        val base = layerManager.layers.firstOrNull()?.rootNode
        if (base != null && base.debug && keyCode == InputConstants.KEY_LSHIFT) base.extraDebug = false
        return super.keyReleased(keyCode, scanCode, modifiers)
    }

    override fun charTyped(codePoint: Char, modifiers: Int): Boolean {
        val top = topNode() ?: return super.charTyped(codePoint, modifiers)
        val event = processCharEvent(top, codePoint, modifiers)
        return event.bypassSuper || super.charTyped(codePoint, modifiers)
    }
}
