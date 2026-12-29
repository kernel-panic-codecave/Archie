package net.kernelpanicsoft.archie.registries

import dev.architectury.registry.registries.DeferredRegister
import dev.architectury.registry.registries.RegistrySupplier
import net.minecraft.resources.ResourceLocation
import kotlin.reflect.KProperty

/**
 * Registers entries of one registry. Extend it with an `object`:
 * ```kotlin
 * object MyItems : RegistryHelper<Item>(DeferredRegister.create("mymod", Registries.ITEM)) {
 *     val CRATE by register("crate") { Item(Item.Properties()) }
 * }
 *
 * // When your mod starts:
 * MyItems.init()
 * ```
 * Declare entries with `by`. Calling `get()` while the object is created fails, because nothing has been
 * registered yet.
 *
 * @param T the type of the entries
 * @property registry registers the entries
 */
abstract class RegistryHelper<T : Any>(val registry: DeferredRegister<T>) {

    /** Registers the entries. Call once when your mod starts. */
    open fun init() = registry.register()

    /**
     * Declares an entry.
     *
     * @param id its id, without the namespace
     * @param supplier creates the entry
     */
    open fun <V : T> register(id: String, supplier: () -> V): RegistrySupplier<V> =
        registry.register(id, supplier)

    /**
     * Declares an entry under a full id.
     *
     * @param id its id, with the namespace
     * @param supplier creates the entry
     */
    open fun <V : T> register(id: ResourceLocation, supplier: () -> V): RegistrySupplier<V> =
        registry.register(id, supplier)

    /** Lets entries be declared with `by`. */
    operator fun <V : T> RegistrySupplier<V>.getValue(any: Any?, property: KProperty<*>): V = get()
}
