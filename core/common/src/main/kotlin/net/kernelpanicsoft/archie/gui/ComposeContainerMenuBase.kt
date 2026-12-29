package net.kernelpanicsoft.archie.gui

import earth.terrarium.common_storage_lib.item.impl.vanilla.AbstractVanillaContainer
import earth.terrarium.common_storage_lib.resources.item.ItemResource
import earth.terrarium.common_storage_lib.storage.base.CommonStorage
import net.kernelpanicsoft.archie.gui.layout.IntRect
import net.kernelpanicsoft.archie.networking.ArchieNetworkChannel
import net.kernelpanicsoft.archie.transfer.ArchieItemMenuSlot
import net.kernelpanicsoft.archie.transfer.CommonStorageMenuSlot
import net.kernelpanicsoft.archie.transfer.ArchieItemStorage
import net.kernelpanicsoft.archie.transfer.VanillaMenuSlot
import net.minecraft.world.Container
import net.minecraft.world.entity.player.Inventory
import net.minecraft.world.entity.player.Player
import net.minecraft.world.inventory.AbstractContainerMenu
import net.minecraft.world.inventory.ClickType
import net.minecraft.world.inventory.MenuType
import net.minecraft.world.inventory.Slot
import net.minecraft.world.item.ItemStack
import net.minecraft.world.level.Level
import java.util.function.Predicate

/**
 * The base of [ComposeBlockContainerMenu] and
 * [ComposeItemContainerMenu][net.kernelpanicsoft.archie.gui.item.ComposeItemContainerMenu]. Extend one of those.
 *
 * All slots are created with the menu, because the server sends their contents before the screen has been laid out.
 * Once it has, [updateSlotData] moves them into place.
 *
 * @param SELF the menu's own class
 * @param type the registered menu type
 * @param id the container id the menu was opened with
 * @param playerInventory the inventory of the player opening the menu
 */
abstract class ComposeContainerMenuBase<SELF : ComposeContainerMenuBase<SELF>>(
    type: MenuType<SELF>,
    id: Int,
    protected val playerInventory: Inventory,
) : AbstractContainerMenu(type, id) {

    /** The slot layout last reported by the screen. The client sends it to the server. */
    var slotData: SlotData = SlotData()
        private set

    /** `true` once [repositionSlots] has run at least once and slot pixel positions are valid. */
    var ready: Boolean = false
        private set

    /** Parallel to [slots], stores which compose layer produced each vanilla slot. */
    private var slotLayerDepthByIndex: IntArray = IntArray(0)
    private var slotClipBoundsByIndex: Array<IntRect?> = emptyArray()

    /**
     * The groups that the slots were last built for. As long as they stay the same, slots are only moved, see
     * [applySlotData].
     */
    private var registeredGroupIds: List<String> = emptyList()

    /** The screen's `leftPos`. Slots are positioned relative to it. */
    var screenLeftPos: Int = 0

    /** The screen's `topPos`. Slots are positioned relative to it. */
    var screenTopPos: Int = 0

    /** Maps slot-group id → the storage that backs it. */
    private val slotHandlers: MutableMap<String, CommonStorage<ItemResource>> = mutableMapOf()
    private val slotFilters: MutableMap<String, Predicate<ItemStack>> = mutableMapOf()

    protected val player: Player = playerInventory.player
    protected val level: Level = player.level()

    /**
     * Starts syncing. A subclass must call this in its `init` block. This class can't, because the subclass's
     * properties aren't assigned yet at that point.
     */
    protected abstract fun onMenuOpened()

    /** Stops syncing. Called when the menu is closed. */
    protected abstract fun onMenuClosed(player: Player)

    /**
     * Whether to lock a slot of the player's inventory. Used for the slot with the item whose menu this is, which would
     * otherwise let it be put into itself.
     *
     * @param index the slot's index in [Inventory]: 0-8 for the hotbar, 9-35 for the rest
     */
    protected open fun isPlayerSlotExcluded(index: Int): Boolean = false

    // ── Slot registration ──────────────────────────────────────────────────

    /** Connects the menu's slot groups to storages. Call [handler] for each one. This can run several times. */
    protected abstract fun registerSlotHandlers()

    /**
     * Registers a generic [CommonStorage] handler for the named slot group.
     */
    protected fun handler(group: String, storage: CommonStorage<ItemResource>, filter: Predicate<ItemStack> = Predicate { true }) {
        slotHandlers[group] = storage
        slotFilters[group] = filter
    }

    // ── Called by the Compose layout ───────────────────────────────────────

    /** Applies the layout reported by the screen. Slots that already exist are moved. */
    fun updateSlotData(data: SlotData) {
        slotData = data
        applySlotData()
        broadcastFullState()
        // Notify server of the new layout so it can validate slot indices
        ArchieNetworkChannel.toServer(data)
    }

    fun slotLayerDepth(slotIndex: Int): Int = slotLayerDepthByIndex.getOrElse(slotIndex) { 0 }
    fun slotClipBounds(slotIndex: Int): IntRect? = slotClipBoundsByIndex.getOrNull(slotIndex)

    /**
     * Whether any of a slot is visible, or it's scrolled out of view. Slots that aren't visible are inactive, so they
     * aren't drawn and can't be clicked.
     */
    fun isSlotVisible(slotIndex: Int): Boolean {
        val clip = slotClipBoundsByIndex.getOrNull(slotIndex) ?: return true
        val slot = slots.getOrNull(slotIndex) ?: return true
        val absX = screenLeftPos + slot.x
        val absY = screenTopPos + slot.y
        return absX + 16 > clip.minX && absX < clip.maxX && absY + 16 > clip.minY && absY < clip.maxY
    }

    /** Moves the slots into place again. Call it after changing [screenLeftPos] or [screenTopPos]. */
    fun refreshSlotPositions() {
        if (slots.isEmpty()) return
        repositionSlots()
        rebuildSlotMetadataMaps()
    }

    /**
     * Applies [slotData]. Slots are only rebuilt if the groups have changed, and moved otherwise. The layout is reported
     * again for every step of a scroll, and new slots each time would break dragging and hovering.
     */
    private fun applySlotData() {
        val enabledGroupIds = slotData.groups.entries.filter { it.value.enabled }.map { it.key }
        if (slots.isEmpty() || enabledGroupIds != registeredGroupIds) {
            rebuildSlots()
            registeredGroupIds = enabledGroupIds
        } else {
            repositionSlots()
        }
        rebuildSlotMetadataMaps()
    }

    /** Creates every slot, including the player's. */
    private fun rebuildSlots() {
        registerSlotHandlers()
        this.slots.clear()
        this.lastSlots.clear()
        this.remoteSlots.clear()
        addMenuSlots()
        addPlayerSlots()
        repositionSlots()
    }

    /** Moves every slot to its place in [slotData], converted to be relative to the screen's position. */
    private fun repositionSlots() {
        var slotIndex = 0

        // Reposition menu slots
        slotData.groups.forEach { (id, group) ->
            if (group.enabled)
            {
                slotHandlers[id]?.let { _ ->
                    for (row in 0 until group.size.height)
                    {
                        for (col in 0 until group.size.width)
                        {
                            if (slotIndex < slots.size)
                            {
                                val mcSlot = slots[slotIndex]
                                mcSlot.x = group.pos.x + 1 + col * 18 - screenLeftPos
                                mcSlot.y = group.pos.y + 1 + row * 18 - screenTopPos
                                slotIndex++
                            }
                        }
                    }
                }
            }
        }

        // Reposition player slots (main inventory 3×9, then hotbar 1×9)
        slotData.playerGroup.let { pg ->
            for (row in 0 until 3) {
                for (col in 0 until 9) {
                    if (slotIndex < slots.size) {
                        slots[slotIndex].x = pg.pos.x + 1 + col * 18 - screenLeftPos
                        slots[slotIndex].y = pg.pos.y + 1 + row * 18 - screenTopPos
                        slotIndex++
                    }
                }
            }
            for (col in 0 until 9) {
                if (slotIndex < slots.size) {
                    slots[slotIndex].x = pg.pos.x + 1 + col * 18 - screenLeftPos
                    slots[slotIndex].y = pg.pos.y + 1 + 58 - screenTopPos
                    slotIndex++
                }
            }
        }
        ready = true
    }

    private fun rebuildSlotMetadataMaps() {
        val depths = ArrayList<Int>(slots.size)
        val clips = ArrayList<IntRect?>(slots.size)

        slotData.groups.forEach { (id, group) ->
            if (!group.enabled) return@forEach
            if (slotHandlers[id] == null) return@forEach
            val clip = group.clip
            repeat(group.size.width * group.size.height) {
                depths += group.layerDepth
                clips += clip
            }
        }

        val playerClip = slotData.playerGroup.clip
        repeat(36) {
            depths += slotData.playerGroup.layerDepth
            clips += playerClip
        }

        while (depths.size < slots.size) {
            depths += 0
            clips += null
        }
        slotLayerDepthByIndex = depths.toIntArray()
        slotClipBoundsByIndex = clips.toTypedArray()
    }

    // ── Internal slot helpers ──────────────────────────────────────────────

    private fun addMenuSlots() {
        slotData.groups.forEach { (id, group) ->
            if (!group.enabled) return@forEach
            slotHandlers[id]?.let { handler ->
                // Use slot-relative coords (subtract screen offset so vanilla adds it back correctly)
                slotGrid(group.pos.x - screenLeftPos, group.pos.y - screenTopPos, group.size.width, group.size.height, handler, slotFilters[id] ?: Predicate { true })
            }
        }
    }

    private fun addPlayerSlots() {
        slotData.playerGroup.let { pg ->
            val relX = pg.pos.x - screenLeftPos
            val relY = pg.pos.y - screenTopPos
            // 3 rows of 9 (main inventory: playerInventory indices 9–35)
            for (row in 0 until 3) {
                for (col in 0 until 9) {
                    playerSlot(col + row * 9 + 9, relX + col * 18, relY + row * 18)
                }
            }
            // Hotbar (playerInventory indices 0–8), 58px below main inventory
            for (col in 0 until 9) {
                playerSlot(col, relX + col * 18, relY + 58)
            }
        }
    }

    /** Adds a slot of the player's inventory, locked if [isPlayerSlotExcluded]. */
    private fun playerSlot(containerIndex: Int, x: Int, y: Int) {
        val excluded = isPlayerSlotExcluded(containerIndex)
        addSlot(object : Slot(playerInventory, containerIndex, x, y)
        {
            override fun mayPlace(itemStack: ItemStack): Boolean = !excluded
            override fun mayPickup(player: Player): Boolean = !excluded
            override fun isActive(): Boolean = isSlotVisible(index)
        })
    }

    // ── Slot grid helper ───────────────────────────────────────────────────

    data class SlotGridLocation(val slot: Int, val x: Int, val y: Int)

    protected fun slotGrid(x: Int, y: Int, width: Int, height: Int, block: SlotGridLocation.() -> Unit) {
        for (row in 0 until height) {
            for (col in 0 until width) {
                SlotGridLocation(col + row * width, x + col * 18, y + row * 18).block()
            }
        }
    }

    protected fun slotGrid(x: Int, y: Int, width: Int, height: Int, container: Container, filter: Predicate<ItemStack> = Predicate { true }) {
        slotGrid(x, y, width, height) { slot(container, filter, slot, this.x, this.y) }
    }

    protected fun slotGrid(x: Int, y: Int, width: Int, height: Int, storage: CommonStorage<ItemResource>, filter: Predicate<ItemStack> = Predicate { true }) {
        slotGrid(x, y, width, height) { slot(storage, filter, slot, this.x, this.y) }
    }

    protected fun slot(mcSlot: Slot) { addSlot(mcSlot) }

    protected fun slot(storage: CommonStorage<ItemResource>, filter: Predicate<ItemStack> = Predicate { true }, slot: Int, x: Int, y: Int) {
        if (slot !in 0 until storage.size()) return
	    when (storage)
	    {
		    is ArchieItemStorage -> slot(storage, filter, slot, x, y)
		    is AbstractVanillaContainer -> slot(storage, filter, slot, x, y)
		    // Any other storage, such as a view of part of another one.
		    else -> addSlot(CommonStorageMenuSlot(storage, filter, slot, x, y, this))
	    }
    }

    protected fun slot(container: Container, filter: Predicate<ItemStack> = Predicate { true }, slot: Int, x: Int, y: Int) {
        addSlot(object : Slot(container, slot, x, y)
        {
            override fun mayPlace(itemStack: ItemStack): Boolean = filter.test(itemStack)
            override fun isActive(): Boolean = isSlotVisible(index)
        })
    }

    protected fun slot(storage: ArchieItemStorage, filter: Predicate<ItemStack> = Predicate { true }, slot: Int, x: Int, y: Int) {
        addSlot(ArchieItemMenuSlot(storage, filter, slot, x, y, this))
    }

    protected fun slot(storage: AbstractVanillaContainer, filter: Predicate<ItemStack> = Predicate { true }, slot: Int, x: Int, y: Int) {
        addSlot(VanillaMenuSlot(storage, filter, slot, x, y, this))
    }

    // ── AbstractContainerMenu overrides ────────────────────────────────────

    /**
     * Moves a stack on shift-click: from the menu to the player's inventory, or the other way. If the menu is full, items
     * move between the inventory and the hotbar.
     */
    override fun quickMoveStack(player: Player, index: Int): ItemStack {
        val slot = slots.getOrNull(index) ?: return ItemStack.EMPTY
        if (slot.container === playerInventory && isPlayerSlotExcluded(slot.containerSlot)) return ItemStack.EMPTY
        if (!slot.hasItem()) return ItemStack.EMPTY

        val stackInSlot = slot.item
        val copied = stackInSlot.copy()

        val totalSlots = slots.size
        val playerSlotCount = 36
        val playerStart = (totalSlots - playerSlotCount).coerceAtLeast(0)
        val playerEndExclusive = totalSlots
        val menuStart = 0
        val menuEndExclusive = playerStart
        val hotbarSize = 9
        val hotbarStart = (playerEndExclusive - hotbarSize).coerceAtLeast(playerStart)
        val inventoryStart = playerStart
        val inventoryEndExclusive = hotbarStart

        val moved = when {
            // From menu -> player inventory/hotbar
            index in menuStart until menuEndExclusive ->
                moveItemStackTo(stackInSlot, playerStart, playerEndExclusive, true)

            // From player main inventory -> menu first, then hotbar fallback
            index in inventoryStart until inventoryEndExclusive -> {
                val movedToMenu = menuEndExclusive > menuStart && moveItemStackTo(stackInSlot, menuStart, menuEndExclusive, false)
                movedToMenu || moveItemStackTo(stackInSlot, hotbarStart, playerEndExclusive, false)
            }

            // From hotbar -> menu first, then main inventory fallback
            index in hotbarStart until playerEndExclusive -> {
                val movedToMenu = menuEndExclusive > menuStart && moveItemStackTo(stackInSlot, menuStart, menuEndExclusive, false)
                movedToMenu || moveItemStackTo(stackInSlot, inventoryStart, inventoryEndExclusive, false)
            }

            else -> false
        }

        if (!moved) return ItemStack.EMPTY

        if (stackInSlot.isEmpty) slot.set(ItemStack.EMPTY) else slot.setChanged()
        slot.onTake(player, stackInSlot)
        return copied
    }

    override fun clicked(slotId: Int, button: Int, clickType: ClickType, player: Player) {
        super.clicked(slotId, button, clickType, player)
        broadcastChanges()
    }

    override fun removed(player: Player)
    {
        super.removed(player)
        onMenuClosed(player)
    }

    // ── Networking ─────────────────────────────────────────────────────────

    companion object {

        /** Registers the packet that sends the slot layout to the server. Call once during mod init. */
        fun register() {
            ArchieNetworkChannel.serverbound(SlotData::class) { data, context ->
                 val menu = context.player.containerMenu
                 if (menu is ComposeContainerMenuBase<*>) {
                     menu.slotData = data
                     // Match slot positions on the server to the client layout
                     menu.applySlotData()
                     menu.broadcastFullState()
                 }
             }
         }
     }
 }
