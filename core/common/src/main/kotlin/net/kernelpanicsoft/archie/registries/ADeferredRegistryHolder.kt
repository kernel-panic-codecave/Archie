package net.kernelpanicsoft.archie.registries

import dev.architectury.platform.Mod
import dev.architectury.registry.registries.DeferredRegister
import dev.architectury.registry.registries.RegistrySupplier
import net.kernelpanicsoft.archie.util.onClient
import net.kernelpanicsoft.archie.util.rem
import net.minecraft.core.Registry
import net.minecraft.resources.ResourceKey
import net.minecraft.resources.ResourceLocation
import kotlin.reflect.KProperty

/**
 * Registers entries of one registry and keeps them in a map by id. Extend it with an `object`:
 * ```kotlin
 * object MyItems : ADeferredRegistryHolder<Item>(MyMod.MOD, Registries.ITEM) {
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
 */
abstract class ADeferredRegistryHolder<T> private constructor(
	private val mod: Mod,
	private val registryKey: ResourceKey<Registry<T>>,
	private val map: MutableMap<ResourceLocation, RegistrySupplier<out T>>
) :
	Map<ResourceLocation, RegistrySupplier<out T>> by map
{
	constructor(mod: Mod, registryKey: ResourceKey<Registry<T>>) : this(mod, registryKey, mutableMapOf())

	private val registry: DeferredRegister<T> = DeferredRegister.create(mod.modId, registryKey)

	/**
	 * Registers the entries. Call once when your mod starts.
	 */
	open fun init()
	{
		registry.register()
	}

	/** Runs [listener] once the entries exist, for example to register a screen or renderer for one. */
	fun listen(listener: () -> Unit)
	{
		waitForRegistry(mod, registryKey, listener)
	}

	/** Looks up a registered entry by its unqualified [id] (namespaced under [mod] automatically). */
	operator fun get(id: String): RegistrySupplier<out T>? = map[mod % id]


	/** Property delegate operator that unwraps a [RegistrySupplier] to its concrete value. */
	operator fun <R : T> RegistrySupplier<R>.getValue(any: Any?, property: KProperty<*>): R
	{
		return get()
	}

	/** Registers an entry under [id] (namespaced under [mod]) and records it in [map]. */
	protected fun <R : T> register(id: String, supplier: (ResourceLocation) -> R): RegistrySupplier<R>
	{
		val ret = registry.register(id) { supplier(mod % id) }
		map[ret.id] = ret
		return ret
	}

	/** Registers an entry under the fully-qualified [id] and records it in [map]. */
	protected fun <R : T> register(id: ResourceLocation, supplier: (ResourceLocation) -> R): RegistrySupplier<R>
	{
		val ret = registry.register(id) { supplier(id) }
		map[ret.id] = ret
		return ret
	}
}