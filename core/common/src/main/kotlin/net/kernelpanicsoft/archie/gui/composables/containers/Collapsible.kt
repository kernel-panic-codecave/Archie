package net.kernelpanicsoft.archie.gui.composables.containers

import androidx.compose.runtime.*
import com.mojang.math.Axis
import net.kernelpanicsoft.archie.gui.animation.AnimationSpec
import net.kernelpanicsoft.archie.gui.animation.Easings
import net.kernelpanicsoft.archie.gui.animation.animateFloat
import net.kernelpanicsoft.archie.gui.composables.basic.Spacer
import net.kernelpanicsoft.archie.gui.composables.basic.Text
import net.kernelpanicsoft.archie.gui.layout.*
import net.kernelpanicsoft.archie.gui.modifiers.Modifier
import net.kernelpanicsoft.archie.gui.modifiers.clipToBounds
import net.kernelpanicsoft.archie.gui.modifiers.appearance.BackgroundModifier
import net.kernelpanicsoft.archie.gui.modifiers.fillMaxHeight
import net.kernelpanicsoft.archie.gui.modifiers.input.PointerEventType
import net.kernelpanicsoft.archie.gui.modifiers.input.onPointerEvent
import net.kernelpanicsoft.archie.gui.modifiers.position.PaddingModifier
import net.kernelpanicsoft.archie.gui.modifiers.position.PaddingValues
import net.kernelpanicsoft.archie.gui.modifiers.width
import net.kernelpanicsoft.archie.gui.nodes.UINode
import net.kernelpanicsoft.archie.gui.util.KColor
import net.kernelpanicsoft.archie.gui.util.extension.invoke
import net.kernelpanicsoft.archie.gui.util.extension.pose
import net.kernelpanicsoft.archie.util.requireMinecraftClient
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.Style
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.milliseconds

private const val COLLAPSIBLE_VISIBILITY_EPSILON = 0.01f

/**
 * A section that opens and closes when its header is clicked.
 * ```kotlin
 * Collapsible(Component.literal("Advanced")) {
 *     Text(Component.literal("Option A"))
 * }
 * ```
 *
 * @param title the text of the header
 * @param initiallyExpanded whether it starts open
 * @param onToggled called with the new state when it's opened or closed
 * @param content what's inside
 */
@Composable
fun Collapsible(
    title: Component,
    modifier: Modifier = Modifier,
    initiallyExpanded: Boolean = false,
    onToggled: (isExpanded: Boolean) -> Unit = {},
    content: @Composable () -> Unit,
) {
    var expanded by remember { mutableStateOf(initiallyExpanded) }
    val expandProgress = animateFloat(
        targetValue = if (expanded) 1f else 0f,
        spec = AnimationSpec(durationMillis = 220.milliseconds, easing = Easings.OutCubic),
    )

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4)) {
        Row(
            modifier = Modifier.onPointerEvent<UINode>(PointerEventType.PRESS) { _, e ->
                expanded = !expanded
                onToggled(expanded)
                e.consume()
            },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5),
        ) {
            CollapsibleArrow(isExpanded = expanded)
            Text(text = title.copy().withStyle(Style.EMPTY.withUnderlined(true)))
        }

        if (expanded || expandProgress > COLLAPSIBLE_VISIBILITY_EPSILON) {
            Layout(
                name = "CollapsibleContent",
                measurePolicy = { _, measurables, constraints ->
                    if (measurables.isEmpty()) return@Layout MeasureResult(0, 0) {}

                    val placeable = measurables.first().measure(
                        constraints.copy(minHeight = 0, maxHeight = Int.MAX_VALUE),
                    )
                    val visibleHeight = (placeable.height * expandProgress)
                        .roundToInt()
                        .coerceAtLeast(0)

                    MeasureResult(placeable.width, visibleHeight) {
                        placeable.placeAt(0, 0)
                    }
                },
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
                        enableScissor(x, y, x + node.width, y + node.height)
                    }

                    override fun renderAfterChildren(
	                    node: UINode,
	                    x: Int,
	                    y: Int,
	                    guiGraphics: GuiGraphics,
	                    mouseX: Int,
	                    mouseY: Int,
	                    partialTick: Float,
                    ) = guiGraphics {
                        disableScissor()
                    }
                },
                // Content past the animated visibleHeight is scissored away; clip its input to
                // match, so a collapsing section stops taking clicks before it finishes closing.
                modifier = Modifier.clipToBounds(),
            ) {
                // Not a Row: the height is unbounded here, to let the animation know the content's full height, and
                // the separator's fillMaxHeight() would make it billions of pixels tall. So the content is measured
                // first and the separator is given its height.
                Layout(
                    name = "Row",
                    measurePolicy = { _, measurables, constraints ->
                        val (separator, box) = measurables
                        val boxPlaceable = box.measure(constraints.copy(minHeight = 0))
                        val separatorPlaceable = separator.measure(
                            constraints.copy(minHeight = boxPlaceable.height, maxHeight = boxPlaceable.height)
                        )
                        val spacing = 5
                        MeasureResult(
                            separatorPlaceable.width + spacing + boxPlaceable.width,
                            maxOf(separatorPlaceable.height, boxPlaceable.height),
                        ) {
                            separatorPlaceable.placeAt(0, 0)
                            boxPlaceable.placeAt(separatorPlaceable.width + spacing, 0)
                        }
                    },
                ) {
                    Spacer(
                        modifier = Modifier
                            .then(PaddingModifier(PaddingValues(left = 5)))
                            .width(1)
                            .fillMaxHeight()
                            .then(BackgroundModifier(KColor.GRAY.argb, KColor.GRAY.argb))
                    )
                    Box(modifier = Modifier.then(PaddingModifier(PaddingValues(left = 5)))) {
                        content()
                    }
                }
            }
        }
    }
}

/** Animated arrow icon that rotates when the collapsible section opens or closes. */
@Composable
private fun CollapsibleArrow(isExpanded: Boolean) {
    val rotation = animateFloat(
        targetValue = if (isExpanded) 90f else 0f,
        spec = AnimationSpec(durationMillis = 260.milliseconds, easing = Easings.OutBack),
    )

    Layout(
        name = "CollapsibleArrow",
        measurePolicy = { _, _, _ -> MeasureResult(8, 8) {} },
        renderer = object : Renderer {
            override fun render(
	            node: UINode, x: Int, y: Int,
	            guiGraphics: GuiGraphics, mouseX: Int, mouseY: Int, partialTick: Float,
            ) = guiGraphics {
                pose {
                    translate(x + node.width / 2f, y + node.height / 2f, 0f)
                    mulPose(Axis.ZP.rotationDegrees(rotation))
                    translate(-(x + node.width / 2f), -(y + node.height / 2f), 0f)
                    drawString(requireMinecraftClient.font, ">", x + 1, y, KColor.WHITE.argb)
                }
            }
        },
    )
}
