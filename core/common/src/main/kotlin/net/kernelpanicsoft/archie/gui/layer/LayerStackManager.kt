package net.kernelpanicsoft.archie.gui.layer

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Composition
import androidx.compose.runtime.CompositionContext
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import net.kernelpanicsoft.archie.gui.animation.AnimationSpec
import net.kernelpanicsoft.archie.gui.animation.Easing
import net.kernelpanicsoft.archie.gui.animation.Easings
import net.kernelpanicsoft.archie.gui.animation.animateFloat
import net.kernelpanicsoft.archie.gui.animation.animateInt
import net.kernelpanicsoft.archie.gui.composables.containers.RootContainer
import net.kernelpanicsoft.archie.gui.composables.modal.AlertDialog
import net.kernelpanicsoft.archie.gui.composables.modal.WizardDialog
import net.kernelpanicsoft.archie.gui.composables.modal.WizardPage
import net.kernelpanicsoft.archie.gui.composables.modal.ChoiceDialog
import net.kernelpanicsoft.archie.gui.composables.modal.ConfirmDialog
import net.kernelpanicsoft.archie.gui.composables.modal.ModalChoice
import net.kernelpanicsoft.archie.gui.composables.modal.PromptDialog
import net.kernelpanicsoft.archie.gui.layout.Box
import net.kernelpanicsoft.archie.gui.layout.BoxMeasurePolicy
import net.kernelpanicsoft.archie.gui.layout.Alignment
import net.kernelpanicsoft.archie.gui.layout.IntCoordinates
import net.kernelpanicsoft.archie.gui.layout.Layout
import net.kernelpanicsoft.archie.gui.layout.Renderer
import net.kernelpanicsoft.archie.gui.layout.Size
import net.kernelpanicsoft.archie.gui.modifiers.Modifier
import net.kernelpanicsoft.archie.gui.modifiers.fillMaxSize
import net.kernelpanicsoft.archie.gui.modifiers.input.PointerEventType
import net.kernelpanicsoft.archie.gui.modifiers.input.onPointerEvent
import net.kernelpanicsoft.archie.gui.modifiers.position.offset
import net.kernelpanicsoft.archie.gui.nodes.UINode
import net.kernelpanicsoft.archie.gui.theme.ThemeData
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.network.chat.Component
import java.util.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import net.kernelpanicsoft.archie.gui.modifiers.position.zIndex
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

/** The screen's [LayerStackManager], for opening modals and other layers. */
val LocalLayerManager = compositionLocalOf<LayerStackManager> {
    error("No LayerManager provided. Are you inside a ComposeScreen?")
}

/**
 * Like [LocalLayerManager], but `null` outside a [net.kernelpanicsoft.archie.gui.ComposeScreen] instead of throwing.
 */
val LocalLayerManagerOrNull = compositionLocalOf<LayerStackManager?> { null }

/** The depth index of the currently composed layer (base layer is `0`). */
val LocalLayerDepth = compositionLocalOf { 0 }

/**
 * Receiver scope for modal layer content, exposing a way to close the modal.
 */
interface ModalScope {
    /**
     * Dismisses (removes) the modal layer that owns this scope.
     */
    fun dismiss()
}

/** Transition defaults applied to every modal pushed through [LayerStackManager.modal]. */
data class ModalTransitionSpec(
    val durationMillis: Duration = 180.milliseconds,
    val easing: Easing = Easings.OutCubic,
    val enterOffsetY: Int = 8,
    val maxBackdropAlpha: Int = 132,
)

/**
 * The layers of a screen: its own content at the bottom, and modals, dropdowns and tooltips on top of it. The top layer
 * gets input first. Get it from [LocalLayerManager].
 *
 * @param parentComposition the screen's composition context
 * @param screenLocals wraps the content of every layer, to provide the screen's composition locals. Layers are separate
 *   compositions, so providing them in the base layer wouldn't reach the others.
 */
class LayerStackManager(
    private val parentComposition: CompositionContext,
    private val screenLocals: @Composable (content: @Composable () -> Unit) -> Unit,
) {

    /** The ordered list of active layers. Layers are rendered bottom-to-top. */
    val layers = mutableStateListOf<Layer>()

    /**
     * The [Theme][net.kernelpanicsoft.archie.gui.theme.Theme]s in the base layer, innermost last. Each adds itself while
     * it's part of the composition.
     */
    internal val themeStack = mutableStateListOf<ThemeData>()

    /** The theme that new layers start with: the innermost one in the base layer, or `null` if it has none. */
    val rootTheme: ThemeData? get() = themeStack.lastOrNull()

    /** The size of the largest layer. */
    val screenSize: Size
        get() = layers.fold(Size(0, 0)) { acc, layer ->
            val node = layer.rootContainerNode ?: return@fold acc
            Size(max(node.width, acc.width), max(node.height, acc.height))
        }

    /** The leftmost and topmost position of any layer. */
    val screenPos: IntCoordinates
        get() = layers.fold(null) { acc, layer ->
            val node = layer.rootContainerNode ?: return@fold acc
            IntCoordinates(min(acc?.x ?: node.x,  node.x), min(acc?.y ?: node.y, node.y))
        } ?: IntCoordinates(0, 0)

    /**
     * Opens a layer. For dialogs use [modal].
     *
     * @param layerContent the layer's content, given a function that closes it
     * @return a function that closes the layer
     */
    fun push(layerContent: @Composable (dismiss: () -> Unit) -> Unit): () -> Unit {
        val layerId = UUID.randomUUID()
        val layerDepth = layers.size
        val layer = Layer(id = layerId, parentComposition = parentComposition, depth = layerDepth) {
            screenLocals {
                CompositionLocalProvider(LocalLayerDepth provides layerDepth) {
                    layerContent { popById(layerId) }
                }
            }
        }
        layers.add(layer)
        return { popById(layerId) }
    }

    /**
     * Opens a modal, which blocks input to the layers below.
     *
     * @param alignment where it's placed on the screen
     * @param dismissOnClickOutside whether clicking outside its content closes it
     * @param onDismissRequest called when it's closed
     * @param content the modal's content
     */
    fun modal(
        alignment: Alignment = Alignment.Center,
        dismissOnClickOutside: Boolean = true,
        transitionSpec: ModalTransitionSpec = ModalTransitionSpec(),
        onDismissRequest: () -> Unit = {},
        content: @Composable ModalScope.() -> Unit,
    ) {
        push { popLayer ->
            var entered by remember { mutableStateOf(false) }
            var closing by remember { mutableStateOf(false) }
            val closeScope = rememberCoroutineScope()
            val progress = animateFloat(
                targetValue = if (entered) 1f else 0f,
                spec = AnimationSpec(durationMillis = transitionSpec.durationMillis, easing = transitionSpec.easing),
            )

            fun requestDismiss() {
                if (closing) return
                closing = true
                entered = false
                onDismissRequest()
                closeScope.launch {
                    delay(transitionSpec.durationMillis)
                    popLayer()
                }
            }

            val scope = object : ModalScope {
                override fun dismiss() = requestDismiss()
            }

            LaunchedEffect(Unit) {
                entered = true
            }

            ModalLayout(
                alignment = alignment,
                dismissOnClickOutside = dismissOnClickOutside,
                onDismissRequest = ::requestDismiss,
                transitionSpec = transitionSpec,
                transitionProgress = progress,
                content = { scope.content() },
            )
        }
    }

    /**
     * Opens a [ConfirmDialog]. It closes after either button.
     *
     * @param onConfirm called when the player confirms
     * @param onCancel called when the player cancels
     * @param content more content, shown above the buttons
     */
    fun confirmDialog(
        title: Component = Component.literal("Confirm Dialog"),
        confirmText: Component = Component.literal("Confirm"),
        cancelText: Component = Component.literal("Cancel"),
        onConfirm: () -> Unit = {},
        onCancel: () -> Unit = {},
        content: @Composable () -> Unit
    ) {
        modal(
            dismissOnClickOutside = false
        ) {

            ConfirmDialog(
                title = title,
                confirmText = confirmText,
                cancelText = cancelText,
                onConfirm = onConfirm,
                onCancel = onCancel,
                content = content
            )
        }
    }

    /**
     * Opens a [WizardDialog], a dialog with several pages. Clicking outside doesn't close it, so that nothing entered so
     * far is lost by accident.
     *
     * @param pages the pages, in order
     * @param onFinish called when the last page is completed
     * @param onCancel called when the player cancels
     */
    fun wizardDialog(
        pages: List<WizardPage>,
        contentWidth: Int = 9 * 18,
        contentHeight: Int? = null,
        onFinish: () -> Unit = {},
        onCancel: () -> Unit = {},
    ) {
        modal(dismissOnClickOutside = false) {
            WizardDialog(
                pages = pages,
                contentWidth = contentWidth,
                contentHeight = contentHeight,
                onFinish = onFinish,
                onCancel = onCancel,
            )
        }
    }

    /**
     * Opens an [AlertDialog], which has a single button.
     *
     * @param onConfirm called when the player presses it
     */
    fun alertDialog(
        title: Component = Component.literal("Alert"),
        message: Component,
        confirmText: Component = Component.literal("OK"),
        onConfirm: () -> Unit = {},
    ) {
        modal(dismissOnClickOutside = false) {
            AlertDialog(
                title = title,
                message = message,
                confirmText = confirmText,
                onConfirm = onConfirm,
            )
        }
    }

    /**
     * Opens a [PromptDialog], which asks for a line of text.
     *
     * @param initialValue the text it starts with
     * @param validator whether the text can be confirmed
     * @param onConfirm called with the text when the player confirms
     * @param onCancel called when the player cancels
     */
    fun promptDialog(
        title: Component = Component.literal("Enter Value"),
        initialValue: String = "",
        prompt: Component = Component.literal("Enter a value:"),
        confirmText: Component = Component.literal("Confirm"),
        cancelText: Component = Component.literal("Cancel"),
        validator: (String) -> Boolean = { true },
        onConfirm: (String) -> Unit,
        onCancel: () -> Unit = {},
    ) {
        modal(dismissOnClickOutside = false) {
            PromptDialog(
                title = title,
                initialValue = initialValue,
                prompt = prompt,
                confirmText = confirmText,
                cancelText = cancelText,
                validator = validator,
                onConfirm = onConfirm,
                onCancel = onCancel,
            )
        }
    }

    /**
     * Opens a [ChoiceDialog], which lets the player pick one of [choices].
     *
     * @param choices the options
     * @param onSelected called with the [value][ModalChoice.value] of the option picked
     * @param onCancel called when the player cancels
     */
    fun <T> choiceDialog(
        title: Component = Component.literal("Choose an Option"),
        message: Component? = null,
        choices: List<ModalChoice<T>>,
        cancelText: Component = Component.literal("Cancel"),
        onSelected: (T) -> Unit,
        onCancel: () -> Unit = {},
    ) {
        modal(dismissOnClickOutside = false) {
            ChoiceDialog(
                title = title,
                message = message,
                choices = choices,
                cancelText = cancelText,
                onSelected = onSelected,
                onCancel = onCancel,
            )
        }
    }

    /**
     * Removes and disposes the topmost layer.
     */
    fun pop() = layers.removeLastOrNull()?.dispose()

    /** Closes the layer with this [id], if there is one. */
    fun popById(id: UUID) {
        val layer = layers.find { it.id == id } ?: return
        layer.dispose()
        layers.remove(layer)
    }

    /**
     * The topmost (most recently pushed) layer, which receives input events first.
     * `null` if the stack is empty.
     */
    val top: Layer? get() = layers.lastOrNull()

    @Composable
    private fun ModalLayout(
        alignment: Alignment,
        onDismissRequest: () -> Unit,
        dismissOnClickOutside: Boolean,
        transitionSpec: ModalTransitionSpec,
        transitionProgress: Float,
        content: @Composable () -> Unit,
    ) {
        val alpha = animateInt(
            targetValue = (transitionSpec.maxBackdropAlpha * transitionProgress.coerceIn(0f, 1f)).roundToInt(),
            spec = AnimationSpec(durationMillis = transitionSpec.durationMillis, easing = transitionSpec.easing),
        )
        val offsetY = animateInt(
            targetValue = ((1f - transitionProgress.coerceIn(0f, 1f)) * transitionSpec.enterOffsetY).roundToInt(),
            spec = AnimationSpec(durationMillis = transitionSpec.durationMillis, easing = transitionSpec.easing),
        )
        var rootModifier = Modifier.fillMaxSize()
        if (dismissOnClickOutside) {
            rootModifier = rootModifier.onPointerEvent<UINode>(PointerEventType.PRESS) { _, event ->
                onDismissRequest()
                event.consume()
            }
        }
        val backdropColor = alpha.coerceIn(0, 255) shl 24
        val backdropRenderer = object : Renderer {
            override fun render(node: UINode, x: Int, y: Int, guiGraphics: GuiGraphics, mouseX: Int, mouseY: Int, partialTick: Float) {
                guiGraphics.fill(x, y, x + node.width, y + node.height, backdropColor)
                guiGraphics.flush()
            }
        }
        Layout(
            name = "ModalBackdrop",
            measurePolicy = remember(alignment) { BoxMeasurePolicy(alignment) },
            renderer = backdropRenderer,
            modifier = rootModifier,
        ) {
            RootContainer(
                modifier = Modifier
                    .offset(x = 0, y = offsetY)
                    .onPointerEvent<UINode>(PointerEventType.PRESS) { _, event -> event.consume() }
                    .zIndex(1f)
            ) {
                content()
            }
        }
    }
}
