package net.kernelpanicsoft.archie.data.common.tags

import net.minecraft.data.tags.TagsProvider
import net.minecraft.resources.ResourceKey
import net.minecraft.resources.ResourceLocation
import net.minecraft.tags.BiomeTags
import net.minecraft.tags.BlockTags
import net.minecraft.tags.EntityTypeTags
import net.minecraft.tags.FluidTags
import net.minecraft.tags.ItemTags
import net.minecraft.tags.TagKey



/**
 * An extension to [TagsProvider.TagAppender] that provides additional functionality.
 */
interface IATagBuilder<T : Any>
{
	/** Sets whether this tag replaces what other data packs have put in it. */
	fun setReplace(replace: Boolean): IATagBuilder<T>

	/** Makes this tag replace what other data packs have put in it. */
	fun replace(): IATagBuilder<T>

	/** Adds an element. */
	fun add(element: T): IATagBuilder<T>

	/** Adds several elements. */
	@SafeVarargs
	fun add(vararg elements: T): IATagBuilder<T>

	/** Adds an element. */
	fun add(registryKey: ResourceKey<T>): IATagBuilder<T>

	/** Adds an element. */
	fun add(id: ResourceLocation): IATagBuilder<T>

	/** Adds an element that may not exist, for example from another mod. */
	fun addOptional(id: ResourceLocation): IATagBuilder<T>

	/** Adds an element that may not exist, for example from another mod. */
	fun addOptional(registryKey: ResourceKey<T>): IATagBuilder<T>

	/** Add multiple optional [ResourceLocation]s to the tag. */
	fun addOptionals(vararg ids: ResourceLocation): IATagBuilder<T>

	/** Add multiple optional [ResourceKey]s to the tag. */
	fun addOptionals(vararg keys: ResourceKey<T>): IATagBuilder<T>

	/** Adds the elements of another tag. It isn't checked whether that tag exists. */
	fun addTag(tag: TagKey<T>): IATagBuilder<T>

	/** Adds the elements of another tag, which may not exist. */
	fun addOptionalTag(id: ResourceLocation): IATagBuilder<T>

	/** Adds the elements of another tag, which may not exist. */
	fun addOptionalTag(tag: TagKey<T>): IATagBuilder<T>

	/** Add multiple optional tags, by id, to this tag. */
	fun addOptionalTags(vararg ids: ResourceLocation): IATagBuilder<T>

	/** Add multiple optional tags to this tag. */
	fun addOptionalTags(vararg tags: TagKey<T>): IATagBuilder<T>

	/** Adds several elements. */
	fun add(vararg ids: ResourceLocation): IATagBuilder<T>

	/** Adds several elements. */
	@SafeVarargs
	fun add(vararg registryKeys: ResourceKey<T>): IATagBuilder<T>

	/** Adds the elements of several other tags. */
	fun addTags(vararg ids: ResourceLocation): IATagBuilder<T>

	/** Adds the elements of several other tags. */
	@SafeVarargs
	fun addTags(vararg tagKeys: TagKey<T>): IATagBuilder<T>
}