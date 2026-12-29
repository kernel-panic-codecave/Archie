package net.kernelpanicsoft.archie.serialization

import net.benwoodworth.knbt.NbtCompound
import net.benwoodworth.knbt.buildNbtCompound
import net.minecraft.nbt.CompoundTag

/**
 * A map of [NBTHolder]s with string keys, declared with [NBTHolder.nestedMapField]. Adding and removing
 * entries saves the map. After changing a field inside an entry, call [touch].
 *
 * @param T what the entries have in common. They can be of different types.
 */
class NestedNBTHolderMap<T : NBTHolder> internal constructor(private val onChange: () -> Unit) : Iterable<Map.Entry<String, T>> {
	private val entries: MutableMap<String, T> = mutableMapOf()

	val keys: Set<String> get() = entries.keys
	val size: Int get() = entries.size

	operator fun get(key: String): T? = entries[key]
	fun containsKey(key: String): Boolean = key in entries

	/**
	 * The entry at [key], or a new one made by [factory] if there is none. [R] isn't checked against an
	 * entry that already exists.
	 */
	fun <R : T> getOrPut(key: String, factory: () -> R): R {
		val existing = entries[key]
		if (existing != null) {
			@Suppress("UNCHECKED_CAST")
			return existing as R
		}
		val created = factory()
		entries[key] = created
		onChange()
		return created
	}

	/** Removes the entry at [key] and returns it, or `null` if there was none. */
	fun remove(key: String): T? {
		val removed = entries.remove(key) ?: return null
		onChange()
		return removed
	}

	fun clear() {
		if (entries.isEmpty()) return
		entries.clear()
		onChange()
	}

	/** Saves the map again. Call it after changing a field inside an entry, which isn't noticed otherwise. */
	fun touch() = onChange()

	override fun iterator(): Iterator<Map.Entry<String, T>> = entries.entries.iterator()

	/**
	 * Replaces every entry with what's saved in [compound], without calling [onChange].
	 *
	 * @param factory creates an entry from its tag, or returns `null` to drop it. It must return a [T]. The
	 *   type doesn't say so because this is also called where [T] isn't known.
	 */
	@Suppress("UNCHECKED_CAST")
	internal fun loadFrom(compound: NbtCompound?, factory: (CompoundTag) -> NBTHolder?) {
		entries.clear()
		compound?.forEach { (key, tag) ->
			val subTag = (tag as? NbtCompound)?.toMinecraft ?: return@forEach
			((factory(subTag)?.also { it.loadFromTag(subTag) }) as T?)?.let { entries[key] = it }
		}
	}

	/** The contents of every entry, by key. */
	internal fun toNbtCompound(): NbtCompound = buildNbtCompound {
		for ((key, holder) in entries) {
			val subTag = CompoundTag()
			holder.saveToTag(subTag)
			put(key, subTag.fromMinecraft)
		}
	}
}
