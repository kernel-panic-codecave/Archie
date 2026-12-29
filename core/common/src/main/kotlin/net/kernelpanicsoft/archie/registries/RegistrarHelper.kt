package net.kernelpanicsoft.archie.registries

import dev.architectury.registry.registries.Registrar
import dev.architectury.registry.registries.RegistrarBuilder
import dev.architectury.registry.registries.RegistrarManager
import net.kernelpanicsoft.archie.util.rem

/**
 * Creates new registries. To add entries to a registry, use [RegistryHelper] or [ADeferredRegistryHolder],
 * also for registries created here.
 *
 * @param modId the namespace of the registries
 */
abstract class RegistrarHelper(private val modId: String)
{
	private val manager = RegistrarManager.get(modId)
	private val lazies = mutableListOf<Lazy<Registrar<*>>>()

	/**
	 * Declares a registry, created when it's first used.
	 *
	 * @param id its id, without the namespace
	 * @param block sets up the registry
	 */
	fun <T : Any> registry(id: String, block: RegistrarBuilder<T>.() -> Unit = {}): Lazy<Registrar<T>>
	{
		return lazy {
			manager.builder<T>(modId % id).apply(block).build()
		}.also { lazies += it }
	}

	/** Forces every custom registry declared via [registry] to be built. */
	fun init()
	{
		lazies.forEach { it.value }
	}
}