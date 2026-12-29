package net.kernelpanicsoft.archie.gui

import androidx.compose.runtime.*
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient
import net.kernelpanicsoft.archie.gui.composables.theme.TextureStates
import net.kernelpanicsoft.archie.gui.layer.LocalLayerDepth
import net.kernelpanicsoft.archie.gui.layout.*
import net.kernelpanicsoft.archie.gui.modifiers.Modifier
import net.kernelpanicsoft.archie.gui.modifiers.onGloballyPositioned
import net.kernelpanicsoft.archie.gui.modifiers.onSizeChanged
import net.kernelpanicsoft.archie.gui.modifiers.position.padding
import net.kernelpanicsoft.archie.gui.modifiers.size
import net.kernelpanicsoft.archie.gui.modifiers.sizeIn
import net.kernelpanicsoft.archie.gui.nodes.UINode
import net.kernelpanicsoft.archie.gui.theme.LocalTheme
import net.kernelpanicsoft.archie.gui.theme.ThemeVariants
import net.kernelpanicsoft.archie.gui.util.extension.drawThemeState
import net.kernelpanicsoft.archie.gui.composables.containers.PLAYER_INVENTORY_GAP
import net.kernelpanicsoft.archie.gui.composables.containers.Scrollable
import net.minecraft.client.gui.GuiGraphics

/** Where a group of slots is on the screen, as reported by the layout to [ComposeContainerMenuBase]. */
@Serializable
data class SlotGroup(
	var pos: IntCoordinates = IntCoordinates(0, 0),
	var size: IntSize = IntSize(0, 0),
	var enabled: Boolean = true,
	var layerDepth: Int = 0,
	var slots: MutableSet<IntCoordinates> = mutableSetOf(),
	var clip: IntRect? = null,
)

/**
 * The slot layout of a [ComposeContainerScreen]: the menu's groups, and the player's inventory in [playerGroup].
 */
@Serializable
data class SlotData(
    val groups: MutableMap<String, SlotGroup> = mutableMapOf(),
    val playerGroup: SlotGroup = SlotGroup(size = IntSize(9, 3)),
) {
    /** All slot coordinates across all groups (does not include [playerGroup]). */
    val slots: Set<IntCoordinates> get() = groups.values.filter { it.enabled }.flatMap { it.slots }.toSet()

    /**
     * For each group, the depths of the layers that have it on screen.
     *
     * A group can only be in one place. If a modal shows slots that the screen below also has, such as the player's
     * inventory, they move to the modal, as those below it can't be used. Not serialized, since the server doesn't need it.
     */
    @Transient
    private val slotGroupClaims: MutableMap<String, List<Int>> = mutableStateMapOf()

    /** The depth of the layer that has the group [id], the topmost of those that ask for it. 0 if none does. */
    fun slotGroupOwner(id: String): Int = slotGroupClaims[id]?.maxOrNull() ?: 0

    /** The [slotGroupOwner] of the player's inventory. */
    val playerSlotsOwner: Int get() = slotGroupOwner(PLAYER_GROUP_ID)

    internal fun claimSlotGroup(id: String, depth: Int) {
        slotGroupClaims[id] = (slotGroupClaims[id] ?: emptyList()) + depth
    }

    internal fun releaseSlotGroup(id: String, depth: Int) {
        val remaining = (slotGroupClaims[id] ?: return) - depth
        if (remaining.isEmpty()) slotGroupClaims.remove(id) else slotGroupClaims[id] = remaining
    }

    companion object {
        /** The id used for the player's inventory by [slotGroupOwner]. It isn't one of the [groups]. */
        const val PLAYER_GROUP_ID: String = "archie:player_inventory"
    }
}

/** Provides the [SlotData] to all composables within a [ComposeContainerScreen]. */
val LocalSlotData = compositionLocalOf { SlotData() }

/** Provides the current [SlotGroup] to [Slot] composables inside a [Slots] container. */
val LocalSlotGroup = compositionLocalOf { SlotGroup() }

/**
 * The visible area of a [Scrollable], for the slots in it.
 *
 * Not Compose state: that would only be updated with the next recomposition, and slots would be clipped to the old area
 * until then.
 */
class SlotClipSource {
	private var origin: IntCoordinates = IntCoordinates(0, 0)
	private var size: Size = Size(0, 0)

	var bounds: IntRect? = null
		private set

	fun updateOrigin(newOrigin: IntCoordinates) {
		origin = newOrigin
		recompute()
	}

	fun updateSize(newSize: Size) {
		size = newSize
		recompute()
	}

	private fun recompute() {
		bounds = if (size.width <= 0 || size.height <= 0) null else IntRect.fromPositionAndSize(origin, size)
	}
}

/** Provides the active [SlotClipSource] (if any) from the nearest ancestor scroll/clip container. */
val LocalSlotClipBounds = compositionLocalOf<SlotClipSource?> { null }

/**
 * A group of slots in a [ComposeContainerScreen].
 *
 * It can be on several layers at once, for example on the screen and in a modal. The slots are then in the topmost one,
 * and the others leave a gap.
 *
 * @param id the name given to `handler(id, storage)` in the menu
 * @param width the number of columns
 * @param height the number of rows
 * @param content the slots, by default a grid of [Slot]s
 * @return the group's position. If it's shown by another layer, this is the position there.
 */
@Composable
fun Slots(
    id: String,
    width: Int = 1,
    height: Int = 1,
    content: @Composable () -> Unit = {
        Column {
            repeat(height) {
                Row {
                    repeat(width) {
                        Slot()
                    }
                }
            }
        }
    },
): SlotGroup {
    val layerDepth = LocalLayerDepth.current
    val clipSource = LocalSlotClipBounds.current
    val group = remember(id) { SlotGroup(size = IntSize(width = width, height = height)) }
    val data = LocalSlotData.current

    var measured by remember(id) { mutableStateOf<Size?>(null) }
    if (!claimSlotGroupPlacement(id, layerDepth)) {
        SlotGroupPlaceholder(measured, Size(width * SLOT_SIZE, height * SLOT_SIZE))
        // The layer above owns the group's entry, so don't write to it.
        return data.groups[id] ?: group
    }

    group.size = IntSize(width = width, height = height)
    group.layerDepth = layerDepth
    data.groups[id] = group
    group.clip = clipSource?.bounds

    DisposableEffect(data, id, group) {
        data.groups[id] = group
        group.enabled = true
        onDispose {
            group.enabled = false
        }
    }

    // Clear slots so re-layout starts fresh each composition pass
    group.slots.clear()

    Box(
        modifier = Modifier
            // So that the gap has the right size if another layer takes over the group.
            .onSizeChanged { measured = it }
            .onGloballyPositioned { coords ->
                group.pos = coords
                group.layerDepth = layerDepth
                // Not remembered: see SlotClipSource.
                group.clip = clipSource?.bounds
                data.groups[id] = group
            }
    ) {
        CompositionLocalProvider(LocalSlotGroup provides group) {
            content()
        }
    }
    return group
}

/**
 * Asks for the group [id] to be placed in the layer at [depth], until this leaves the composition.
 *
 * @return whether this is where it's placed
 */
@Composable
private fun claimSlotGroupPlacement(id: String, depth: Int): Boolean {
    val data = LocalSlotData.current
    DisposableEffect(data, id, depth) {
        data.claimSlotGroup(id, depth)
        onDispose { data.releaseSlotGroup(id, depth) }
    }
    return data.slotGroupOwner(id) == depth
}

/**
 * The gap left by a group that another layer has taken over, so that the layout below doesn't move.
 *
 * @param measured the group's size when it was last here
 * @param fallback used if it never was
 */
@Composable
private fun SlotGroupPlaceholder(measured: Size?, fallback: Size) {
    val size = measured ?: fallback
    Box(modifier = Modifier.size(size.width, size.height)) {}
}

/**
 * A single slot. Use it in [Slots] if you need something other than a grid.
 *
 * @param texture the theme texture
 */
@Composable
fun Slot(texture: String = "slot", modifier: Modifier = Modifier) {
    val data  = LocalSlotData.current
    val group = LocalSlotGroup.current
    val menu  = LocalContainerMenu.current
    val theme = LocalTheme.current
    val composableTheme = theme.getComposableTheme(texture)
    val state = composableTheme.getState(TextureStates.DEFAULT, ThemeVariants.DEFAULT)
    var lastPos by remember { mutableStateOf(IntCoordinates(0, 0)) }
    Layout(
        name = "Slot",
        measurePolicy = { _, _, constraints ->
            MeasureResult(constraints.minWidth, constraints.minHeight) {}
        },
        renderer = object : Renderer {
            override fun render(
                node: UINode, x: Int, y: Int,
                guiGraphics: GuiGraphics, mouseX: Int, mouseY: Int, partialTick: Float,
            ) {
                guiGraphics.drawThemeState(state, x, y, node.width, node.height)

                super.render(node, x, y, guiGraphics, mouseX, mouseY, partialTick)
            }
        },
        modifier = Modifier
            .sizeIn(minWidth = 18, minHeight = 18)
            .onGloballyPositioned { pos ->
                if (pos == lastPos) return@onGloballyPositioned // Skip if position hasn't changed since last report
                if (group.slots.contains(lastPos))
                    group.slots.remove(lastPos)
                group.slots.add(pos)
                lastPos = pos
                tryUpdateMenu(data, menu)
            }
            .then(modifier),
    )
}

/**
 * The player's inventory, with the hotbar below.
 *
 * It can be on several layers at once, like [Slots]. The slots are then in the topmost one.
 */
@Composable
fun PlayerSlots() {
    val data = LocalSlotData.current
    val layerDepth = LocalLayerDepth.current
    val clipSource = LocalSlotClipBounds.current

    if (!claimSlotGroupPlacement(SlotData.PLAYER_GROUP_ID, layerDepth)) {
        // Always the same size, so there's no need to measure it.
        SlotGroupPlaceholder(measured = null, fallback = Size(PLAYER_ROW_WIDTH, PLAYER_ROW_HEIGHT))
        return
    }

    val screen = LocalContainerScreen.current
    data.playerGroup.layerDepth = layerDepth
    data.playerGroup.clip = clipSource?.bounds

    // Clear so re-layout starts fresh
    data.playerGroup.slots.clear()

    Box(
        modifier = Modifier.onGloballyPositioned { coords ->
            data.playerGroup.pos = coords
            data.playerGroup.layerDepth = layerDepth
            // Not remembered: see SlotClipSource.
            data.playerGroup.clip = clipSource?.bounds
            // Set here, so that the label moves with the slots when another layer takes them over. It's above them, which is
            // why the y offset is negative.
            screen.inventoryLabelPos = coords + offset(x = PLAYER_LABEL_OFFSET_X, y = PLAYER_LABEL_OFFSET_Y)
        }
    ) {
        Column {
            // 3 rows of 9 (main inventory)
            repeat(3) {
                Row {
                    repeat(9) {
                        PlayerSlot()
                    }
                }
            }
            // Hotbar (1 row of 9)
            Row(modifier = Modifier.padding(top = 4)) {
                repeat(9) { PlayerSlot() }
            }
        }
    }
}

/** A single player-inventory slot cell that tracks its position in [SlotData.playerGroup]. */
@Composable
private fun PlayerSlot(texture: String = "slot", modifier: Modifier = Modifier) {
    val data = LocalSlotData.current
    val menu = LocalContainerMenu.current
    val theme = LocalTheme.current
    val composableTheme = theme.getComposableTheme(texture)
    val state = composableTheme.getState(TextureStates.DEFAULT, ThemeVariants.DEFAULT)
    var lastPos by remember { mutableStateOf(IntCoordinates(0, 0)) }
    Layout(
        name = "PlayerSlot",
        measurePolicy = { _, _, constraints ->
            MeasureResult(constraints.minWidth, constraints.minHeight) {}
        },
        renderer = object : Renderer {
            override fun render(
                node: UINode, x: Int, y: Int,
                guiGraphics: GuiGraphics, mouseX: Int, mouseY: Int, partialTick: Float,
            ) {
                guiGraphics.drawThemeState(state, x, y, node.width, node.height)

                super.render(node, x, y, guiGraphics, mouseX, mouseY, partialTick)
            }
        },
        modifier = modifier
            .sizeIn(minWidth = 18, minHeight = 18)
            .onGloballyPositioned { pos ->
                if (pos == lastPos) return@onGloballyPositioned // Skip if position hasn't changed since last report
                if (data.playerGroup.slots.contains(lastPos))
                    data.playerGroup.slots.remove(lastPos)
                data.playerGroup.slots.add(pos)
                lastPos = pos
                tryUpdateMenu(data, menu)
            },
    )
}

/** Reports the layout to the menu, once all groups have a position. */
private fun tryUpdateMenu(data: SlotData, menu: ComposeContainerMenuBase<*>) {
    val namedGroupsFull = data.groups.values.all { g -> g.slots.size >= g.size.width * g.size.height }
    val playerGroupFull = data.playerGroup.slots.size >= 36
    if (namedGroupsFull && playerGroupFull) {
        menu.updateSlotData(data)
    }
}

/** The size of a slot, including its border. */
private const val SLOT_SIZE = 18

/** The size of the player's inventory, including the gap above the hotbar. */
private const val PLAYER_ROW_WIDTH = 9 * SLOT_SIZE
private const val PLAYER_ROW_HEIGHT = 4 * SLOT_SIZE + 4

/** Where the inventory label is, relative to the slots. As in Minecraft's own screens. */
private const val PLAYER_LABEL_OFFSET_X = 1
private const val PLAYER_LABEL_OFFSET_Y = 3 - PLAYER_INVENTORY_GAP
