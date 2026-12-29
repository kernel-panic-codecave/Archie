package net.kernelpanicsoft.archie.serialization

import net.benwoodworth.knbt.NbtCompound
import net.benwoodworth.knbt.buildNbtCompound
import net.minecraft.nbt.CompoundTag

/**
 * A list of [NBTHolder]s, declared with [NBTHolder.nestedListField]. Adding and removing entries saves
 * the list. After changing a field inside an entry, call [touch].
 *
 * Saved as a compound with the indices as keys, for the same reason as [ArchieStorageList].
 *
 * @param T what the entries have in common. They can be of different types.
 */
class NestedNBTHolderList<T : NBTHolder> internal constructor(private val onChange: () -> Unit) : Iterable<T> {
	private val entries: MutableList<T> = mutableListOf()

	val size: Int get() = entries.size
	operator fun get(index: Int): T = entries[index]

	/** Adds the entry made by [factory] and returns it. */
	fun <R : T> add(factory: () -> R): R {
		val created = factory()
		entries += created
		onChange()
		return created
	}

	/** Removes the entry at [index] and returns it. */
	fun removeAt(index: Int): T {
		val removed = entries.removeAt(index)
		onChange()
		return removed
	}

	fun clear() {
		if (entries.isEmpty()) return
		entries.clear()
		onChange()
	}

	/** Saves the list again. Call it after changing a field inside an entry, which isn't noticed otherwise. */
	fun touch() = onChange()

	override fun iterator(): Iterator<T> = entries.iterator()

	/**
	 * Replaces every entry with what's saved in [compound], without calling [onChange]. See
	 * [NestedNBTHolderMap.loadFrom] for the type of [factory].
	 */
	@Suppress("UNCHECKED_CAST")
	internal fun loadFrom(compound: NbtCompound?, factory: (CompoundTag) -> NBTHolder?) {
		entries.clear()
		compound ?: return
		compound.keys.mapNotNull { it.toIntOrNull() }.sorted().forEach { index ->
			val tag = compound.getValue(index.toString())
			val subTag = (tag as? NbtCompound)?.toMinecraft ?: return@forEach
			((factory(subTag)?.also { it.loadFromTag(subTag) }) as T?)?.let { entries += it }
		}
	}

	/** The contents of every entry, by index. */
	internal fun toNbtCompound(): NbtCompound = buildNbtCompound {
		entries.forEachIndexed { index, holder ->
			val subTag = CompoundTag()
			holder.saveToTag(subTag)
			put(index.toString(), subTag.fromMinecraft)
		}
	}
}
