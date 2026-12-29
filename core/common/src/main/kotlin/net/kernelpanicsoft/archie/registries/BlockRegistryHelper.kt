package net.kernelpanicsoft.archie.registries

import dev.architectury.registry.registries.DeferredRegister
import dev.architectury.registry.registries.RegistrySupplier
import net.minecraft.core.registries.Registries
import net.minecraft.world.item.BlockItem
import net.minecraft.world.item.Item
import net.minecraft.world.level.block.Block

/**
 * Registers blocks along with their items:
 * ```kotlin
 * object MyBlocks : BlockRegistryHelper<Block>("mymod") {
 *     val CRATE by block("crate") { Block(BlockBehaviour.Properties.of()) }
 * }
 *
 * // When your mod starts:
 * MyBlocks.init()
 * ```
 *
 * @param T the type of the blocks
 * @param modId the namespace to register them under
 */
@Suppress("UNCHECKED_CAST")
open class BlockRegistryHelper<T : Block>(modId: String) : RegistryHelper<T>(
    DeferredRegister.create(modId, Registries.BLOCK) as DeferredRegister<T>,
) {
    /** Registers the blocks' items. */
    open val itemRegistry: DeferredRegister<Item> = DeferredRegister.create(modId, Registries.ITEM)

    override fun init() = super.init().also { itemRegistry.register() }

    /**
     * Registers a block and its item.
     *
     * @param id the id of both, without the namespace
     * @param itemSupplier creates the item. A plain [BlockItem] by default, or `null` for no item.
     * @param supplier creates the block
     */
    open fun <V : T> block(
        id: String,
        itemSupplier: ((V, Item.Properties) -> BlockItem)? = { block, props -> BlockItem(block, props) },
        supplier: () -> V,
    ): RegistrySupplier<V> {
        val holder = register(id, supplier)
        if (itemSupplier != null) itemRegistry.register(id) { itemSupplier(holder.get(), Item.Properties()) }
        return holder
    }
}
