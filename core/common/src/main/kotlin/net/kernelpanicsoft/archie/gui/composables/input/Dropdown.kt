package net.kernelpanicsoft.archie.gui.composables.input

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import net.kernelpanicsoft.archie.gui.composables.basic.Text
import net.kernelpanicsoft.archie.gui.composables.containers.Panel
import net.kernelpanicsoft.archie.gui.composables.containers.Scrollable
import net.kernelpanicsoft.archie.gui.layer.LocalLayerManagerOrNull
import net.kernelpanicsoft.archie.gui.layout.Alignment
import net.kernelpanicsoft.archie.gui.layout.Arrangement
import net.kernelpanicsoft.archie.gui.layout.Box
import net.kernelpanicsoft.archie.gui.layout.Column
import net.kernelpanicsoft.archie.gui.layout.IntCoordinates
import net.kernelpanicsoft.archie.gui.layout.Row
import net.kernelpanicsoft.archie.gui.modifiers.Modifier
import net.kernelpanicsoft.archie.gui.modifiers.fillMaxSize
import net.kernelpanicsoft.archie.gui.modifiers.height
import net.kernelpanicsoft.archie.gui.modifiers.input.PointerEventType
import net.kernelpanicsoft.archie.gui.modifiers.input.onPointerEvent
import net.kernelpanicsoft.archie.gui.modifiers.onGloballyPositioned
import net.kernelpanicsoft.archie.gui.modifiers.onSizeChanged
import net.kernelpanicsoft.archie.gui.modifiers.position.offset
import net.kernelpanicsoft.archie.gui.modifiers.position.zIndex
import net.kernelpanicsoft.archie.gui.modifiers.width
import net.kernelpanicsoft.archie.gui.nodes.UINode
import net.kernelpanicsoft.archie.gui.theme.LocalTheme
import net.minecraft.network.chat.Component

/** The height of an option. */
private const val OPTION_HEIGHT = 14

/** How far an open list is above the widgets after it. Only for a list that isn't in a layer of its own. */
private const val EXPANDED_Z = 10f

/** Glyphs on the trigger showing which way the list will go. */
private const val COLLAPSED_GLYPH = "▼"
private const val EXPANDED_GLYPH = "▲"

/**
 * An option of a [Dropdown].
 *
 * @property value passed to `onSelected`
 * @property label the text shown
 * @property enabled whether it can be picked
 */
data class DropdownOption<T>(
    val value: T,
    val label: Component,
    val enabled: Boolean = true,
)

/**
 * Lets the player pick one of several options from a list. Clicking outside the list closes it.
 *
 * The list opens in a layer of its own, so that a [Scrollable][net.kernelpanicsoft.archie.gui.composables.containers.Scrollable]
 * or panel around it doesn't cut it off. That only works in Archie's screens. Elsewhere it opens in place.
 *
 * @param selected the value picked, or `null` to show [placeholder]
 * @param onSelected called with the value that was picked
 * @param enabled whether it can be opened
 */
@Composable
fun <T> Dropdown(
    options: List<DropdownOption<T>>,
    selected: T?,
    onSelected: (T) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: Component = Component.literal("Select..."),
    enabled: Boolean = true,
    width: Int = 120,
    maxVisibleOptions: Int = 5,
) {
    var expanded by remember { mutableStateOf(false) }
    var anchor by remember { mutableStateOf(IntCoordinates(0, 0)) }
    var triggerHeight by remember { mutableStateOf(0) }
    val layers = LocalLayerManagerOrNull.current

    // Don't stay open without any options.
    if (options.isEmpty() && expanded) expanded = false

    val selectedLabel = options.firstOrNull { it.value == selected }?.label ?: placeholder

    // The list is a separate composition. This keeps it up to date.
    val currentOptions by rememberUpdatedState(options)
    val currentSelected by rememberUpdatedState(selected)
    val currentOnSelected by rememberUpdatedState(onSelected)

    DisposableEffect(expanded, layers) {
        if (!expanded || layers == null) return@DisposableEffect onDispose { }
        val dismiss = layers.push {
            DropdownOverlay(
                anchor = anchor,
                triggerHeight = triggerHeight,
                width = width,
                maxVisibleOptions = maxVisibleOptions,
                options = currentOptions,
                selected = currentSelected,
                onPicked = { picked ->
                    expanded = false
                    if (picked != currentSelected) currentOnSelected(picked)
                },
                onDismiss = { expanded = false },
            )
        }
        // Also when the dropdown is removed while it's open.
        onDispose { dismiss() }
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(2),
        modifier = Modifier.zIndex(if (expanded && layers == null) EXPANDED_Z else 0f).then(modifier),
    ) {
        Button(
            onClick = { if (options.isNotEmpty()) expanded = !expanded },
            enabled = enabled && options.isNotEmpty(),
            modifier = Modifier
                .width(width)
                .onGloballyPositioned { anchor = it }
                .onSizeChanged { triggerHeight = it.height },
        ) {
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.width(width - 8),
            ) {
                Text(selectedLabel, dropShadow = false)
                Text(Component.literal(if (expanded) EXPANDED_GLYPH else COLLAPSED_GLYPH), dropShadow = false)
            }
        }

        // Without layers, the list opens in place.
        if (expanded && layers == null) {
            DropdownList(
                options = options,
                selected = selected,
                width = width,
                maxVisibleOptions = maxVisibleOptions,
                onPicked = { picked ->
                    expanded = false
                    if (picked != selected) onSelected(picked)
                },
            )
        }
    }
}

/**
 * The list, with an area behind it that covers the screen and closes it when clicked.
 *
 * It's an ordinary layer because a modal would darken the screen. It mustn't use a
 * [RootContainer][net.kernelpanicsoft.archie.gui.composables.containers.RootContainer]: a container screen's position is
 * worked out from those, and this one would be as large as the screen.
 */
@Composable
private fun <T> DropdownOverlay(
    anchor: IntCoordinates,
    triggerHeight: Int,
    width: Int,
    maxVisibleOptions: Int,
    options: List<DropdownOption<T>>,
    selected: T?,
    onPicked: (T) -> Unit,
    onDismiss: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .onPointerEvent<UINode>(PointerEventType.PRESS) { _, event ->
                onDismiss()
                event.consume()
            },
        contentAlignment = Alignment.TopStart,
    ) {
        Box(modifier = Modifier.offset(x = anchor.x, y = anchor.y + triggerHeight)) {
            DropdownList(
                options = options,
                selected = selected,
                width = width,
                maxVisibleOptions = maxVisibleOptions,
                onPicked = onPicked,
            )
        }
    }
}

/** The option list itself, shared by the layer-hosted and inline paths so the two cannot drift apart. */
@Composable
private fun <T> DropdownList(
    options: List<DropdownOption<T>>,
    selected: T?,
    width: Int,
    maxVisibleOptions: Int,
    onPicked: (T) -> Unit,
) {
    val theme = LocalTheme.current
    val listHeight = minOf(options.size, maxVisibleOptions) * OPTION_HEIGHT

    Panel(variant = "slot") {
        Scrollable(modifier = Modifier.width(width).height(listHeight)) {
            Column {
                for ((value, label, enabled) in options) {
                    Button(
                        onClick = { onPicked(value) },
                        texture = "surface",
                        variant = "slot_inverted",
                        enabled = enabled,
                        modifier = Modifier.width(width - 6),
                    ) {
                        Text(
	                        label,
                            dropShadow = false,
                            color = if (value == selected) theme.darkTextColor else theme.lightTextColor,
                        )
                    }
                }
            }
        }
    }
}
