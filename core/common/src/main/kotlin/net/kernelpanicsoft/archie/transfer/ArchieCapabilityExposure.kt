package net.kernelpanicsoft.archie.transfer

import dev.architectury.registry.registries.RegistrySupplier
import earth.terrarium.common_storage_lib.context.ItemContext
import earth.terrarium.common_storage_lib.energy.EnergyApi
import earth.terrarium.common_storage_lib.fluid.FluidApi
import earth.terrarium.common_storage_lib.item.ItemApi
import earth.terrarium.common_storage_lib.lookup.BlockLookup
import earth.terrarium.common_storage_lib.lookup.ItemLookup
import earth.terrarium.common_storage_lib.resources.fluid.FluidResource
import earth.terrarium.common_storage_lib.resources.item.ItemResource
import earth.terrarium.common_storage_lib.storage.base.CommonStorage
import earth.terrarium.common_storage_lib.storage.base.ValueStorage
import net.minecraft.core.Direction
import net.minecraft.world.item.Item
import net.minecraft.world.item.ItemStack
import net.minecraft.world.level.block.entity.BlockEntity
import net.minecraft.world.level.block.entity.BlockEntityType

/**
 * Lets other mods' pipes and hoppers use a block entity's storages. Call these once for each block entity
 * type, when your mod starts:
 * ```kotlin
 * object MyBlockEntities : ADeferredRegistryHolder<BlockEntityType<*>>(MyMod.MOD, Registries.BLOCK_ENTITY_TYPE) {
 *     val TANK = register("tank") { BlockEntityType.Builder.of(::TankBlockEntity, MyBlocks.TANK).build(null) }
 * }
 *
 * MyBlockEntities.TANK.exposeFluidStorage { tank, side -> tank.fluid }
 * ```
 * The storages are registered with Common Storage Lib's [ItemApi], [FluidApi] and [EnergyApi], which pass
 * them on to Fabric's Transfer API and NeoForge's capabilities. Other mods don't need Archie or Common
 * Storage Lib to see them.
 */
@Suppress("unused")
object ArchieCapabilityExposure

/** See [ArchieCapabilityExposure]. Exposes this block entity type's [ArchieItemStorage] to [ItemApi.BLOCK]. */
fun <T : BlockEntity> BlockEntityType<T>.exposeItemStorage(selector: (T, Direction?) -> CommonStorage<ItemResource>?) {
    exposeToBlockLookup(ItemApi.BLOCK, selector)
}

/** [exposeItemStorage] overload for a selector that doesn't need the query direction. */
fun <T : BlockEntity> BlockEntityType<T>.exposeItemStorage(selector: (T) -> CommonStorage<ItemResource>?) {
    exposeItemStorage { be, _ -> selector(be) }
}

/** See [ArchieCapabilityExposure]. Exposes this block entity type's [ArchieFluidStorage] to [FluidApi.BLOCK]. */
fun <T : BlockEntity> BlockEntityType<T>.exposeFluidStorage(selector: (T, Direction?) -> CommonStorage<FluidResource>?) {
    exposeToBlockLookup(FluidApi.BLOCK, selector)
}

/** [exposeFluidStorage] overload for a selector that doesn't need the query direction. */
fun <T : BlockEntity> BlockEntityType<T>.exposeFluidStorage(selector: (T) -> CommonStorage<FluidResource>?) {
    exposeFluidStorage { be, _ -> selector(be) }
}

/** See [ArchieCapabilityExposure]. Exposes this block entity type's [ArchieEnergyStorage] to [EnergyApi.BLOCK]. */
fun <T : BlockEntity> BlockEntityType<T>.exposeEnergyStorage(selector: (T, Direction?) -> ValueStorage?) {
    exposeToBlockLookup(EnergyApi.BLOCK, selector)
}

/** [exposeEnergyStorage] overload for a selector that doesn't need the query direction. */
fun <T : BlockEntity> BlockEntityType<T>.exposeEnergyStorage(selector: (T) -> ValueStorage?) {
    exposeEnergyStorage { be, _ -> selector(be) }
}

/**
 * Registers [selector] with a lookup. It goes through [BlockLookup.onRegister] because `registerSelf` only
 * accepts blocks.
 */
@Suppress("UNCHECKED_CAST")
private fun <T : BlockEntity, S> BlockEntityType<T>.exposeToBlockLookup(
    lookup: BlockLookup<S, Direction?>,
    selector: (T, Direction?) -> S?,
) {
    lookup.onRegister { registrar ->
        registrar.registerBlockEntities(
	        { blockEntity, direction -> selector(blockEntity as T, direction) },
            this,
        )
    }
}

// For a RegistrySupplier: these wait until the entry is registered, so they can be called right away.

fun <T : BlockEntity> RegistrySupplier<BlockEntityType<T>>.exposeItemStorage(selector: (T, Direction?) -> CommonStorage<ItemResource>?) =
    listen { it.exposeItemStorage(selector) }

fun <T : BlockEntity> RegistrySupplier<BlockEntityType<T>>.exposeItemStorage(selector: (T) -> CommonStorage<ItemResource>?) =
    listen { it.exposeItemStorage(selector) }

fun <T : BlockEntity> RegistrySupplier<BlockEntityType<T>>.exposeFluidStorage(selector: (T, Direction?) -> CommonStorage<FluidResource>?) =
    listen { it.exposeFluidStorage(selector) }

fun <T : BlockEntity> RegistrySupplier<BlockEntityType<T>>.exposeFluidStorage(selector: (T) -> CommonStorage<FluidResource>?) =
    listen { it.exposeFluidStorage(selector) }

fun <T : BlockEntity> RegistrySupplier<BlockEntityType<T>>.exposeEnergyStorage(selector: (T, Direction?) -> ValueStorage?) =
    listen { it.exposeEnergyStorage(selector) }

fun <T : BlockEntity> RegistrySupplier<BlockEntityType<T>>.exposeEnergyStorage(selector: (T) -> ValueStorage?) =
    listen { it.exposeEnergyStorage(selector) }

// Items. ItemApi.ITEM isn't connected to either loader's own system, so only mods that use Common
// Storage Lib can see these.

/** Exposes this item's [ArchieItemStorage] (e.g. a bag/backpack's contents) to [ItemApi.ITEM]. */
fun Item.exposeItemStorage(selector: (ItemStack, ItemContext) -> CommonStorage<ItemResource>?) {
    ItemApi.ITEM.registerSelf({ stack, context -> selector(stack, context) }, this)
}
