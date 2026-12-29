package net.kernelpanicsoft.archie.data.common.tags

import dev.architectury.extensions.injected.InjectedRegistryEntryExtension
import net.kernelpanicsoft.archie.Archie
import net.kernelpanicsoft.archie.data.IADataProvider
import net.kernelpanicsoft.archie.registries.holder
import dev.architectury.platform.Mod
import net.minecraft.core.Holder
import net.minecraft.core.HolderLookup
import net.minecraft.core.Registry
import net.minecraft.core.RegistryAccess
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.core.registries.Registries
import net.minecraft.data.PackOutput
import net.minecraft.data.tags.TagsProvider
import net.minecraft.resources.ResourceKey
import net.minecraft.resources.ResourceLocation
import net.minecraft.tags.*
import net.minecraft.world.entity.EntityType
import net.minecraft.world.item.Item
import net.minecraft.world.level.biome.Biome
import net.minecraft.world.level.block.Block
import net.minecraft.world.level.material.Fluid
import java.util.*
import java.util.concurrent.CompletableFuture
import java.util.function.Consumer
import java.util.function.Function
import kotlin.jvm.optionals.getOrNull
import kotlin.system.exitProcess

abstract class ATagsProvider<T : Any>(
	override val output: PackOutput, override val mod: Mod, registryKey: ResourceKey<out Registry<T>>,
	registries: CompletableFuture<HolderLookup.Provider>, override val exitOnError: Boolean
) : TagsProvider<T>(output, registryKey, registries), IADataProvider
{
	final override fun addTags(registries: HolderLookup.Provider)
	{
		runCatching {
			generate(registries)
		}.onFailure {
			Archie.LOGGER.error(
				"Data Provider $name failed with exception: ${it.message}\n" +
						"Stacktrace: ${it.stackTraceToString()}"
			)
			if (exitOnError) exitProcess(-1)
		}
	}

	/** Add the tags here, for example with `TAG += element` or `TAG { add(element) }`. */
	abstract fun generate(registries: HolderLookup.Provider)

	/**
	 * Finds an entry of this provider's registry.
	 *
	 * @throws IllegalStateException if it doesn't exist
	 */
	protected open fun lookup(registries: HolderLookup.Provider, key: ResourceKey<T>): T
	{
		val registryLookup = registries.lookupOrThrow(registryKey)
		return registryLookup.getOrThrow(key).value()
	}

	/**
	 * Finds an entry of this provider's registry.
	 *
	 * @throws IllegalStateException if it doesn't exist
	 */
	protected open fun lookup(registries: HolderLookup.Provider, key: ResourceLocation): T
	{
		return lookup(registries, ResourceKey.create(registryKey, key))
	}

	/**
	 * Override to enable adding objects to the tag builder directly.
	 */
	open fun reverseLookup(element: T): ResourceKey<T>
	{
		val registry =
			RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY).registry(registryKey).getOrNull()

		if (registry != null)
		{
			val key: Optional<ResourceKey<T>> = registry.getResourceKey(element)

			if (key.isPresent)
			{
				return key.get()
			}
		}

		throw UnsupportedOperationException("Adding objects is not supported by $javaClass")
	}

	@Suppress("UNCHECKED_CAST")
	protected fun <E : Any> reverseLookupInjected(element: E): ResourceKey<E>
	{
		return ((element as InjectedRegistryEntryExtension<E>).holder as Holder.Reference<E>).key()
	}

	/** A builder that adds to this tag. */
	operator fun TagKey<T>.invoke(): IATagBuilder<T>
	{
		return ATagBuilderPlatform.createTagBuilder(super.tag(this), this@ATagsProvider)
	}

	/** Adds to this tag. */
	operator fun TagKey<T>.invoke(block: IATagBuilder<T>.() -> Unit)
	{
		this().apply(block)
	}

	/** Adds an element to this tag. */
	operator fun TagKey<T>.plusAssign(tag: T)
	{
		this().add(tag)
	}

	/** Adds an element to this tag. */
	operator fun TagKey<T>.plusAssign(tag: ResourceKey<T>)
	{
		this().add(tag)
	}

	/** Adds an element to this tag. */
	operator fun TagKey<T>.plusAssign(tag: ResourceLocation)
	{
		this().add(tag)
	}

	/** Adds the elements of another tag to this one. */
	operator fun TagKey<T>.plusAssign(tag: TagKey<T>)
	{
		this().addTag(tag)
	}

	/** Adds several elements to this tag. */
	operator fun TagKey<T>.plusAssign(tags: List<T>)
	{
		this().apply { tags.forEach(this::add) }
	}

	/** Adds several elements to this tag. */
	@JvmName("plusAssignKeyList")
	operator fun TagKey<T>.plusAssign(tags: List<ResourceKey<T>>)
	{
		this().apply { tags.forEach(this::add) }
	}

	/** Adds several elements to this tag. */
	@JvmName("plusAssignLocList")
	operator fun TagKey<T>.plusAssign(tags: List<ResourceLocation>)
	{
		this().apply { tags.forEach(this::add) }
	}

	/** Adds the elements of several other tags to this one. */
	@JvmName("plusAssignTagList")
	operator fun TagKey<T>.plusAssign(tags: List<TagKey<T>>)
	{
		this().apply { tags.forEach(this::addTag) }
	}

	operator fun TagKey<T>.timesAssign(tag: ResourceKey<T>)
	{
		this().addOptional(tag)
	}

	operator fun TagKey<T>.timesAssign(tag: ResourceLocation)
	{
		this().addOptional(tag)
	}

	operator fun TagKey<T>.timesAssign(tag: TagKey<T>)
	{
		this().addOptionalTag(tag)
	}

	@JvmName("timesAssignKeyList")
	operator fun TagKey<T>.timesAssign(tags: List<ResourceKey<T>>)
	{
		this().apply { tags.forEach(this::addOptional) }
	}

	@JvmName("timesAssignLocList")
	operator fun TagKey<T>.timesAssign(tags: List<ResourceLocation>)
	{
		this().apply { tags.forEach(this::addOptional) }
	}

	@JvmName("timesAssignTagList")
	operator fun TagKey<T>.timesAssign(tags: List<TagKey<T>>)
	{
		this().apply { tags.forEach(this::addOptionalTag) }

	}

	@Deprecated("Don't use this, use the platform agnostic version", ReplaceWith("tag()"))
	override fun tag(tag: TagKey<T>): TagAppender<T>
	{
		throw IllegalStateException("Usage of vanilla \"tag\" method in an ArchieTagsProvider is prohibited. use the platform agnostic \"invoke\" operator instead")
	}

	override fun getName(): String = format("${
		registryKey.location().path.split("/").last().split("_")
			.joinToString(" ") { it.replaceFirstChar(Char::uppercase) }
	} Tags")

	/** Generates block tags. */
	abstract class BlockTagsProvider(
		output: PackOutput,
		mod: Mod,
		registriesFuture: CompletableFuture<HolderLookup.Provider>,
		exitOnError: Boolean
	) :
		ATagsProvider<Block>(output, mod, Registries.BLOCK, registriesFuture, exitOnError)
	{
		override fun reverseLookup(element: Block): ResourceKey<Block>
		{
			return reverseLookupInjected(element)
		}
	}

	/** Generates item tags. */
	abstract class ItemTagsProvider :
		ATagsProvider<Item>
	{
		/** With block tags to [copy] from. */
		constructor(
			output: PackOutput,
			mod: Mod,
			registriesFuture: CompletableFuture<HolderLookup.Provider>,
			blockTagsProvider: BlockTagsProvider?,
			exitOnError: Boolean

		) : super(output, mod, Registries.ITEM, registriesFuture, exitOnError)
		{
			this.blockTagBuilderProvider =
				if (blockTagsProvider == null) null else Function<TagKey<Block>, TagBuilder> { tag: TagKey<Block> ->
					blockTagsProvider.getOrCreateRawBuilder(
						tag
					)
				}
		}

		/** Without block tags, so [copy] can't be used. */
		constructor(
			output: PackOutput,
			mod: Mod,
			registriesFuture: CompletableFuture<HolderLookup.Provider>,
			exitOnError: Boolean

		) : this(output, mod, registriesFuture, null, exitOnError)


		private val blockTagBuilderProvider: Function<TagKey<Block>, TagBuilder>?

		/** Adds everything in a block tag to an item tag. Needs a provider that was created with block tags. */
		fun copy(blockTag: TagKey<Block>, itemTag: TagKey<Item>)
		{
			val blockTagBuilder = Objects.requireNonNull(
				this.blockTagBuilderProvider,
				"Pass Block tag provider via constructor to use copy"
			)!!.apply(blockTag)
			val itemTagBuilder: TagBuilder = this.getOrCreateRawBuilder(itemTag)
			blockTagBuilder.build().forEach(Consumer { entry: TagEntry ->
				itemTagBuilder.add(
					entry
				)
			})
		}

		override fun reverseLookup(element: Item): ResourceKey<Item>
		{
			return reverseLookupInjected(element)
		}
	}

	/** Generates fluid tags. */
	abstract class FluidTagsProvider(
		output: PackOutput,
		mod: Mod,
		registriesFuture: CompletableFuture<HolderLookup.Provider>,
		exitOnError: Boolean
	) :
		ATagsProvider<Fluid>(output, mod, Registries.FLUID, registriesFuture, exitOnError)
	{
		override fun reverseLookup(element: Fluid): ResourceKey<Fluid>
		{
			return reverseLookupInjected(element)
		}
	}

	/** Generates entity type tags. */
	abstract class EntityTypeTagsProvider(
		output: PackOutput,
		mod: Mod,
		registriesFuture: CompletableFuture<HolderLookup.Provider>,
		exitOnError: Boolean
	) :
		ATagsProvider<EntityType<*>>(output, mod, Registries.ENTITY_TYPE, registriesFuture, exitOnError)
	{
		override fun reverseLookup(element: EntityType<*>): ResourceKey<EntityType<*>>
		{
			return reverseLookupInjected(element)
		}
	}

	/** Generates biome tags. Add biomes by their [ResourceKey], as they only exist in data packs. */
	abstract class BiomeTagsProvider(
		output: PackOutput,
		mod: Mod,
		registriesFuture: CompletableFuture<HolderLookup.Provider>, exitOnError: Boolean
	) :
		ATagsProvider<Biome>(output, mod, Registries.BIOME, registriesFuture, exitOnError)
	{
		override fun reverseLookup(element: Biome): ResourceKey<Biome>
		{
			throw UnsupportedOperationException("You can't look up a biome in the registry since Minecraft doesn't have a biome registry")
		}
	}

}