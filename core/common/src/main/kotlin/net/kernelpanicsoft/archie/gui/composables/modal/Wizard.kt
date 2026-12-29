package net.kernelpanicsoft.archie.gui.composables.modal

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import net.kernelpanicsoft.archie.gui.animation.AnimationSpec
import net.kernelpanicsoft.archie.gui.animation.animatePulse
import net.kernelpanicsoft.archie.gui.composables.basic.Text
import net.kernelpanicsoft.archie.gui.composables.containers.Surface
import net.kernelpanicsoft.archie.gui.composables.input.Button
import net.kernelpanicsoft.archie.gui.layer.ModalScope
import net.kernelpanicsoft.archie.gui.layout.Alignment
import net.kernelpanicsoft.archie.gui.layout.Arrangement
import net.kernelpanicsoft.archie.gui.layout.Column
import net.kernelpanicsoft.archie.gui.layout.Layout
import net.kernelpanicsoft.archie.gui.layout.MeasurePolicy
import net.kernelpanicsoft.archie.gui.layout.MeasureResult
import net.kernelpanicsoft.archie.gui.layout.Renderer
import net.kernelpanicsoft.archie.gui.layout.Row
import net.kernelpanicsoft.archie.gui.modifiers.Modifier
import net.kernelpanicsoft.archie.gui.modifiers.clipToBounds
import net.kernelpanicsoft.archie.gui.modifiers.height
import net.kernelpanicsoft.archie.gui.modifiers.position.margin
import net.kernelpanicsoft.archie.gui.modifiers.position.padding
import net.kernelpanicsoft.archie.gui.modifiers.width
import net.kernelpanicsoft.archie.gui.nodes.UINode
import net.kernelpanicsoft.archie.gui.theme.LocalTheme
import net.kernelpanicsoft.archie.gui.util.extension.invoke
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.network.chat.Component
import kotlin.math.roundToInt

/** The default width of the pages, as wide as nine slots. */
private const val DEFAULT_CONTENT_WIDTH = 9 * 18

/** The default animation between pages. */
private val DEFAULT_SLIDE_SPEC = AnimationSpec()

/** Whether the player can go on from a [WizardPage]. Checked on every recomposition, so it can depend on state. */
sealed interface WizardValidation {

    /** The page is complete; the forward button is enabled. */
    data object Valid : WizardValidation

    /**
     * The player can't go on yet.
     *
     * @property reason why not, shown below the page
     */
    data class Blocked(val reason: Component? = null) : WizardValidation
}

/**
 * A page of a [Wizard].
 *
 * @property id identifies the page, even if others are added or removed
 * @property title the title shown
 * @property forwardText the text of the button to go on, instead of the wizard's own
 * @property validate whether the player can go on
 * @property content the page
 */
data class WizardPage(
    val id: String,
    val title: Component,
    val forwardText: Component? = null,
    val validate: () -> WizardValidation = { WizardValidation.Valid },
    val content: @Composable () -> Unit,
)

/** Keeps [WizardScope.page] from being called inside a page. */
@DslMarker
annotation class WizardDsl

/** Receiver scope for the [Wizard] DSL `builder` lambda. */
@WizardDsl
class WizardScope internal constructor() {
    private val pages = mutableListOf<WizardPage>()

    /** Declares a page with the given [id] and [title], in order. */
    fun page(
        id: String,
        title: Component,
        forwardText: Component? = null,
        validate: () -> WizardValidation = { WizardValidation.Valid },
        content: @Composable () -> Unit,
    ) {
        pages += WizardPage(id, title, forwardText, validate, content)
    }

    /** Declares a page from a pre-built [WizardPage]. */
    fun page(page: WizardPage) {
        pages += page
    }

    internal fun reset() = pages.clear()

    internal fun build(): List<WizardPage> = pages.toList()
}

/** Which page a [Wizard] is on. Create it with [rememberWizardState]. Pass your own to change the page yourself. */
@Stable
class WizardState internal constructor(initialIndex: Int) {

    /** Index of the page currently showing. */
    var currentIndex by mutableIntStateOf(initialIndex)
        private set

    /**
     * Which way the last change went: 1 for forward, -1 for back. Stored, because the previous page isn't known any more once
     * the animation runs.
     */
    internal var direction by mutableIntStateOf(1)
        private set

    /** Whether there is a page before the current one. */
    val canGoBack: Boolean get() = currentIndex > 0

    /** Whether [currentIndex] is the final page of a wizard with [pageCount] pages. */
    fun isLastPage(pageCount: Int): Boolean = currentIndex >= pageCount - 1

    /** Moves to [index], sliding in the direction the move implies. A move to the current page does nothing. */
    fun moveTo(index: Int) {
        if (index == currentIndex) return
        direction = if (index > currentIndex) 1 else -1
        currentIndex = index
    }

    /** Advances one page, stopping at the last of [pageCount]. */
    fun next(pageCount: Int) {
        if (currentIndex < pageCount - 1) moveTo(currentIndex + 1)
    }

    /** Steps back one page, stopping at the first. */
    fun back() {
        if (canGoBack) moveTo(currentIndex - 1)
    }

    /** Returns to the first page. Worth calling when reopening a wizard whose state outlives one showing. */
    fun reset() {
        direction = -1
        currentIndex = 0
    }

    /** Keeps [currentIndex] within [pageCount] pages, as there can be fewer than before. */
    internal fun ensureRange(pageCount: Int) {
        if (pageCount <= 0) return
        if (currentIndex > pageCount - 1) currentIndex = pageCount - 1
        if (currentIndex < 0) currentIndex = 0
    }
}

/** Creates and remembers a [WizardState] starting on [initialIndex]. */
@Composable
fun rememberWizardState(initialIndex: Int = 0): WizardState = remember { WizardState(initialIndex) }

/**
 * The animation between two pages: which one is leaving, and how far it is.
 *
 * When the page changes, the animation hasn't restarted yet and still reads as finished. Until it has, this reports 0.
 * Otherwise the old page would be removed at once, or one frame of the finished layout would be drawn.
 */
@Stable
internal class WizardTransition(initialIndex: Int) {

    /** The page currently being navigated to. */
    var shownIndex by mutableIntStateOf(initialIndex)
        private set

    /** The page being left, or `null` when settled on one page. */
    var outgoingIndex by mutableStateOf<Int?>(null)
        private set

    /** Whether the page has changed but the animation hasn't restarted yet. */
    private var awaitingSweep by mutableStateOf(false)

    /** What the animation was at when the page changed. It has restarted once it's lower. */
    private var progressAtChange by mutableFloatStateOf(1f)

    /**
     * Updates the state, and returns how far the animation is.
     *
     * @param rawProgress what the animation itself reports, which is behind when the page has just changed
     */
    fun advance(currentIndex: Int, pageIndices: IntRange, rawProgress: Float): Float {
        if (shownIndex != currentIndex) {
            outgoingIndex = shownIndex.takeIf { it in pageIndices }
            shownIndex = currentIndex
            awaitingSweep = true
            progressAtChange = rawProgress
        }
        // Compared to its value at the change, not to 1: the page can change while an animation is still running.
        if (awaitingSweep && (rawProgress < progressAtChange || progressAtChange <= 0f)) awaitingSweep = false

        val progress = if (awaitingSweep) 0f else rawProgress
        if (!awaitingSweep && progress >= 1f) outgoingIndex = null
        return progress
    }
}

/**
 * Where both pages are during the animation, as distances from the left edge.
 *
 * @param progress 0 at the start, with the new page just outside, and 1 when it has arrived
 * @param direction 1 if the new page comes from the right, -1 from the left
 * @return the position of the old page and of the new one
 */
internal fun wizardSlideOffsets(width: Int, progress: Float, direction: Int): Pair<Int, Int> {
    val travelled = (width * progress).roundToInt()
    return -direction * travelled to direction * (width - travelled)
}

/**
 * Shows a page, or two while they're changing.
 *
 * @param outgoing the page that is leaving, or `null`
 * @param progress how far the animation is, from 0 to 1
 * @param direction 1 when going forward, -1 when going back
 */
@Composable
private fun WizardViewport(
    progress: Float,
    direction: Int,
    modifier: Modifier = Modifier,
    outgoing: (@Composable () -> Unit)?,
    incoming: @Composable () -> Unit,
) {
    // Not remembered: it closes over `progress`, which changes every frame of the transition, and a
    // remembered policy would keep placing pages at the offset the animation started with.
    val measurePolicy = MeasurePolicy { _, measurables, constraints ->
        val pages = measurables.map { it.measure(constraints.copy(minWidth = 0, minHeight = 0, maxHeight = Int.MAX_VALUE)) }
        val width = if (constraints.maxWidth != Int.MAX_VALUE) constraints.maxWidth else (pages.maxOfOrNull { it.width } ?: 0)
        // The taller of the two pages, so the frame does not jolt to a new height partway through a
        // slide and then settle back.
        val height = pages.maxOfOrNull { it.height } ?: 0

        MeasureResult(width, height) {
            if (pages.size >= 2) {
                val (outgoingX, incomingX) = wizardSlideOffsets(width, progress, direction)
                pages[0].placeAt(outgoingX, 0)
                pages[1].placeAt(incomingX, 0)
            } else {
                pages.firstOrNull()?.placeAt(0, 0)
            }
        }
    }

    Layout(
        name = "WizardViewport",
        measurePolicy = measurePolicy,
        renderer = object : Renderer {
            override fun render(node: UINode, x: Int, y: Int, guiGraphics: GuiGraphics, mouseX: Int, mouseY: Int, partialTick: Float) = guiGraphics {
                enableScissor(x, y, x + node.width, y + node.height)
            }

            override fun renderAfterChildren(node: UINode, x: Int, y: Int, guiGraphics: GuiGraphics, mouseX: Int, mouseY: Int, partialTick: Float) = guiGraphics {
                disableScissor()
            }
        },
        modifier = Modifier.clipToBounds().then(modifier),
    ) {
        // Composition order is load-bearing: the measure policy places child 0 as the outgoing page.
        outgoing?.invoke()
        incoming()
    }
}

/**
 * Several pages, one shown at a time, with buttons to go on, go back and cancel.
 *
 * The button to go on says [nextText], and [finishText] on the last page. It's disabled while the page is
 * [WizardValidation.Blocked].
 *
 * @param pages the pages, in order
 * @param contentHeight the height of the pages, or `null` for each to have its own
 * @param onCancel called when the player cancels. Close the dialog here.
 * @param onFinish called when the player goes on from the last page
 */
@Composable
fun Wizard(
    pages: List<WizardPage>,
    state: WizardState = rememberWizardState(),
    modifier: Modifier = Modifier,
    contentWidth: Int = DEFAULT_CONTENT_WIDTH,
    contentHeight: Int? = null,
    backText: Component = Component.literal("Back"),
    cancelText: Component = Component.literal("Cancel"),
    nextText: Component = Component.literal("Next"),
    finishText: Component = Component.literal("Finish"),
    transitionSpec: AnimationSpec = DEFAULT_SLIDE_SPEC,
    onCancel: () -> Unit = {},
    onFinish: () -> Unit = {},
) {
    if (pages.isEmpty()) return
    state.ensureRange(pages.size)

    val theme = LocalTheme.current
    val page = pages[state.currentIndex]
    val validation = page.validate()
    val isLast = state.isLastPage(pages.size)

    // Sweeps 0 -> 1 on each page change and holds at 1 otherwise, including on first composition -
    // so a freshly opened wizard shows its first page settled rather than sliding in from nowhere.
    val rawProgress = animatePulse(key = state.currentIndex, from = 0f, to = 1f, spec = transitionSpec)
    val transition = remember { WizardTransition(state.currentIndex) }
    val progress = transition.advance(state.currentIndex, pages.indices, rawProgress)
    val outgoingIndex = transition.outgoingIndex

    Column(verticalArrangement = Arrangement.spacedBy(4), horizontalAlignment = Alignment.CenterHorizontally, modifier = modifier) {
        Text(text = page.title, color = theme.darkTextColor, dropShadow = false)

        val viewportModifier = Modifier.width(contentWidth).let { if (contentHeight != null) it.height(contentHeight) else it }
        WizardViewport(
            progress = progress,
            direction = state.direction,
            modifier = viewportModifier,
            outgoing = outgoingIndex?.let { index -> { pages[index].content() } },
            incoming = page.content,
        )

        // Occupies its row only when there is something to say, so a valid page does not carry a
        // blank line where the explanation would go.
        (validation as? WizardValidation.Blocked)?.reason?.let { reason ->
            Text(text = reason, color = theme.darkTextColor, dropShadow = false)
        }

        Row(
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.margin(top = 4).width(contentWidth),
        ) {
            Button(onClick = { state.back() }, enabled = state.canGoBack) {
                Text(backText, dropShadow = false)
            }
            Button(onClick = { onCancel() }) {
                Text(cancelText, dropShadow = false)
            }
            Button(
                onClick = { if (isLast) onFinish() else state.next(pages.size) },
                enabled = validation is WizardValidation.Valid,
            ) {
                Text(page.forwardText ?: if (isLast) finishText else nextText, dropShadow = false)
            }
        }
    }
}

/** A [Wizard] with its pages declared in [builder]. */
@Composable
fun Wizard(
    modifier: Modifier = Modifier,
    state: WizardState? = null,
    contentWidth: Int = DEFAULT_CONTENT_WIDTH,
    contentHeight: Int? = null,
    backText: Component = Component.literal("Back"),
    cancelText: Component = Component.literal("Cancel"),
    nextText: Component = Component.literal("Next"),
    finishText: Component = Component.literal("Finish"),
    transitionSpec: AnimationSpec = DEFAULT_SLIDE_SPEC,
    onCancel: () -> Unit = {},
    onFinish: () -> Unit = {},
    builder: WizardScope.() -> Unit,
) {
    val scope = remember { WizardScope() }
    scope.reset()
    scope.builder()

    Wizard(
        pages = scope.build(),
        state = state ?: rememberWizardState(),
        modifier = modifier,
        contentWidth = contentWidth,
        contentHeight = contentHeight,
        backText = backText,
        cancelText = cancelText,
        nextText = nextText,
        finishText = finishText,
        transitionSpec = transitionSpec,
        onCancel = onCancel,
        onFinish = onFinish,
    )
}

/**
 * A [Wizard] as a dialog, which closes when it's cancelled or finished. Open it with
 * [wizardDialog][net.kernelpanicsoft.archie.gui.layer.LayerStackManager.wizardDialog].
 */
@Composable
fun ModalScope.WizardDialog(
    pages: List<WizardPage>,
    state: WizardState = rememberWizardState(),
    contentWidth: Int = DEFAULT_CONTENT_WIDTH,
    contentHeight: Int? = null,
    backText: Component = Component.literal("Back"),
    cancelText: Component = Component.literal("Cancel"),
    nextText: Component = Component.literal("Next"),
    finishText: Component = Component.literal("Finish"),
    transitionSpec: AnimationSpec = DEFAULT_SLIDE_SPEC,
    onCancel: () -> Unit = {},
    onFinish: () -> Unit = {},
) {
    // Padding on the Surface rather than margin on the content, matching ModalDialogScaffold.
    Surface(modifier = Modifier.padding(4)) {
        Wizard(
            pages = pages,
            state = state,
            contentWidth = contentWidth,
            contentHeight = contentHeight,
            backText = backText,
            cancelText = cancelText,
            nextText = nextText,
            finishText = finishText,
            transitionSpec = transitionSpec,
            onCancel = {
                onCancel()
                dismiss()
            },
            onFinish = {
                onFinish()
                dismiss()
            },
        )
    }
}
