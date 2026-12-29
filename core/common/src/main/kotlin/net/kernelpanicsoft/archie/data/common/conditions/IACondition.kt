package net.kernelpanicsoft.archie.data.common.conditions

import com.mojang.serialization.Codec
import com.mojang.serialization.MapCodec
import net.minecraft.core.Holder
import net.minecraft.core.Registry
import net.minecraft.resources.ResourceKey
import net.minecraft.resources.ResourceLocation
import net.minecraft.tags.TagKey

/**
 * Decides while a data pack is loading whether a recipe or other entry is used. Conditions work the same on
 * both loaders.
 *
 * Archie's are listed in [ABuiltinConditions]. When generating data, `archie-datagen`'s `AConditionBuilder` is
 * the easiest way to combine them. Register your own with [register].
 */
interface IACondition
{
	/** Evaluates this condition against [context], returning whether it holds. */
	fun test(context: IContext): Boolean

	/** Reads and writes this type of condition. */
	val codec: MapCodec<out IACondition>

	/** The condition type's registered id, matching the key it was [register]ed under. */
	val identifier: ResourceLocation

	/** Read-only view of loaded tags/registries available to [test] while a condition is evaluated. */
	interface IContext
	{
		/**
		 * Return the requested tag if available, or an empty tag otherwise.
		 */
		fun <T> getTag(key: TagKey<T>): Collection<Holder<T>>
		{
			return getAllTags(key.registry()).getOrDefault(key.location(), setOf<Holder<T>>())
		}

		/**
		 * Return all the loaded tags for the passed registry, or an empty map if none is available.
		 * Note that the map and the tags are unmodifiable.
		 */
		fun <T> getAllTags(registry: ResourceKey<out Registry<T>>): Map<ResourceLocation, Collection<Holder<T>>>

		/**
		 * Return the registry entry for the specified [ResourceKey]
		 */
		fun <T> getRegistryEntry(key: ResourceKey<T>) : T?
		{
			return getRegistry<T>(ResourceKey.createRegistryKey(key.registry()))[key]
		}

		/**
		 * Return the registry entry for the given [ResourceLocation] in the [Registry] specified by the registry key
		 */
		fun <T> getRegistryEntry(registry: ResourceKey<out Registry<T>>, key: ResourceLocation): T?
		{
			return getRegistryEntry(ResourceKey.create(registry, key))
		}

		/**
		 * Return the [Registry] for the given registry key
		 */
		fun <T> getRegistry(registry: ResourceKey<out Registry<T>>): Registry<T>
	}

	companion object
	{
		/** Registers condition type [T] under [identifier] so it can be decoded via [CODEC]. */
		inline fun <reified T : IACondition> register(identifier: ResourceLocation, codec: MapCodec<T>)
		{
			AConditionsPlatform.register(identifier, codec)
		}

		/** The dispatch codec that decodes any registered [IACondition] type by its [identifier]. */
		val CODEC: Codec<IACondition>
			get() = AConditionsPlatform.codec()
	}
}