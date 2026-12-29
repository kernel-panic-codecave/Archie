package net.kernelpanicsoft.archie.gui

import net.kernelpanicsoft.archie.gui.blockentity.BlockEntityStateManager
import net.kernelpanicsoft.archie.gui.blockentity.ComposeBlockEntityState
import net.kernelpanicsoft.archie.gui.blockentity.getOrCreateBlockEntityState
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.Container
import net.minecraft.world.entity.player.Inventory
import net.minecraft.world.entity.player.Player
import net.minecraft.world.inventory.MenuType
import net.minecraft.world.level.block.entity.BlockEntity

/**
 * A menu for a block entity. See [ComposeContainerMenuBase] for how slots work.
 * ```kotlin
 * class CrateMenu(id: Int, inventory: Inventory, crate: CrateBlockEntity) :
 *     ComposeBlockContainerMenu<CrateBlockEntity, CrateMenu>(MyMenus.CRATE, id, inventory, crate) {
 *     override fun registerSlotHandlers() {
 *         handler("items", tile.items)
 *     }
 * }
 * ```
 *
 * @param T the block entity's class
 * @param SELF the menu's own class
 * @param type the registered menu type
 * @param id the container id the menu was opened with
 * @param playerInventory the inventory of the player opening the menu
 * @param tile the block entity
 */
abstract class ComposeBlockContainerMenu<T : BlockEntity, SELF : ComposeBlockContainerMenu<T, SELF>>(
    type: MenuType<SELF>,
    id: Int,
    playerInventory: Inventory,
    protected val tile: T,
) : ComposeContainerMenuBase<SELF>(type, id, playerInventory) {

    val blockEntityState: ComposeBlockEntityState = getOrCreateBlockEntityState(tile.blockPos)

    init
    {
        // Not in the base class's init, which runs before `tile` is assigned.
        onMenuOpened()
    }

    override fun onMenuOpened()
    {
        BlockEntityStateManager.registerBlockEntity(tile)
        if (!level.isClientSide)
        {
            BlockEntityStateManager.addTrackedPlayer(tile, player as ServerPlayer)
        }
    }

    override fun onMenuClosed(player: Player)
    {
        if (!level.isClientSide)
        {
            BlockEntityStateManager.removeTrackedPlayer(tile, player as ServerPlayer)
            // Other players may still have it open.
            if (!BlockEntityStateManager.hasTrackedPlayers(tile)) BlockEntityStateManager.unregisterBlockEntity(tile)
        }
        else
        {
            // The client tracks nobody; its container is per-screen and goes with the screen.
            BlockEntityStateManager.unregisterBlockEntity(tile)
        }
    }

    /** Whether this menu belongs to [blockEntity]. */
    internal fun isFor(blockEntity: BlockEntity): Boolean = tile === blockEntity

    /**
     * Whether [player] may keep the menu open: the block entity is still there and within reach. Override it for a menu
     * that can be used from further away.
     */
    override fun stillValid(player: Player): Boolean = Container.stillValidBlockEntity(tile, player)
}
