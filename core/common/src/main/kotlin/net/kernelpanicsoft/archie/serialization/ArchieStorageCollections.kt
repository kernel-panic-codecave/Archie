package net.kernelpanicsoft.archie.serialization

import earth.terrarium.common_storage_lib.storage.base.UpdateManager
import net.benwoodworth.knbt.NbtCompound
import net.benwoodworth.knbt.NbtTag
import net.benwoodworth.knbt.buildNbtCompound

/**
 * A map of storages with string keys, declared with [NBTHolder.itemMapField],
 * [NBTHolder.fluidMapField] or [NBTHolder.energyMapField]. The field decides the size of every storage
 * in it.
 */
class ArchieStorageMap<T : UpdateManager<NbtTag>> internal constructor(
	private val factory: () -> T,
	private val onChange: () -> Unit,
) : Iterable<Map.Entry<String, T>> {
	private val entries: MutableMap<String, T> = mutableMapOf()

	val keys: Set<String> get() = entries.keys
	val size: Int get() = entries.size

	operator fun get(key: String): T? = entries[key]
	fun containsKey(key: String): Boolean = key in entries

	/** The storage at [key], created if needed. */
	fun getOrPut(key: String): T {
		val existing = entries[key]
		if (existing != null) return existing
		val created = factory()
		entries[key] = created
		onChange()
		return created
	}

	/** Removes the storage at [key] and returns it, or `null` if there was none. */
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

	override fun iterator(): Iterator<Map.Entry<String, T>> = entries.entries.iterator()

	/** Replaces every entry with what's saved in [compound]. */
	internal fun loadFrom(compound: NbtCompound?) {
		entries.clear()
		compound?.forEach { (key, snapshot) -> entries[key] = factory().apply { readSnapshot(snapshot) } }
	}

	/** The contents of every storage, by key. */
	internal fun toNbtCompound(): NbtCompound = buildNbtCompound {
		for ((key, storage) in entries) put(key, storage.createSnapshot())
	}
}

/**
 * A list of storages, declared with [NBTHolder.itemListField], [NBTHolder.fluidListField] or
 * [NBTHolder.energyListField]. The field decides the size of every storage in it.
 *
 * Saved as a compound with the indices as keys. knbt can only build an NBT list when its element type is
 * known at compile time, and here it isn't.
 */
class ArchieStorageList<T : UpdateManager<NbtTag>> internal constructor(
	private val factory: () -> T,
	private val onChange: () -> Unit,
) : Iterable<T> {
	private val entries: MutableList<T> = mutableListOf()

	val size: Int get() = entries.size
	operator fun get(index: Int): T = entries[index]

	/** Adds a new, empty storage and returns it. */
	fun add(): T {
		val created = factory()
		entries += created
		onChange()
		return created
	}

	/** Removes the storage at [index] and returns it. */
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

	override fun iterator(): Iterator<T> = entries.iterator()

	/** Replaces every entry with what's saved in [compound]. */
	internal fun loadFrom(compound: NbtCompound?) {
		entries.clear()
		compound ?: return
		compound.keys.mapNotNull { it.toIntOrNull() }.sorted().forEach { index ->
			entries += factory().apply { readSnapshot(compound.getValue(index.toString())) }
		}
	}

	/** The contents of every storage, by index. */
	internal fun toNbtCompound(): NbtCompound = buildNbtCompound {
		entries.forEachIndexed { index, storage -> put(index.toString(), storage.createSnapshot()) }
	}
}
