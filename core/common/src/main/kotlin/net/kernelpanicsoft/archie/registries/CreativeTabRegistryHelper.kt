package net.kernelpanicsoft.archie.registries

import dev.architectury.registry.CreativeTabRegistry
import dev.architectury.registry.registries.DeferredRegister
import dev.architectury.registry.registries.RegistrySupplier
import net.minecraft.core.registries.Registries
import net.minecraft.world.item.CreativeModeTab

/**
 * Registers creative tabs:
 * ```kotlin
 * object MyTabs : CreativeTabRegistryHelper<CreativeModeTab>("mymod") {
 *     val MAIN by create("main") {
 *         title(Component.translatable("itemGroup.mymod.main"))
 *         icon { ItemStack(MyBlocks.CRATE) }
 *         displayItems { _, output -> output.accept(MyBlocks.CRATE) }
 *     }
 * }
 *
 * // When your mod starts:
 * MyTabs.init()
 * ```
 *
 * @param T the type of the tabs
 * @param modId the namespace to register them under
 */
@Suppress("UNCHECKED_CAST")
open class CreativeTabRegistryHelper<T : CreativeModeTab>(modId: String) : RegistryHelper<T>(
    DeferredRegister.create(modId, Registries.CREATIVE_MODE_TAB) as DeferredRegister<T>,
) {
    /**
     * Registers a creative tab.
     *
     * @param id its id, without the namespace
     * @param block sets up the tab
     */
    open fun <V : T> create(id: String, block: CreativeModeTab.Builder.() -> Unit): RegistrySupplier<V> =
        register<V>(id) { CreativeTabRegistry.create(block) as V }
}
