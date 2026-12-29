package net.kernelpanicsoft.archie.serialization

import net.benwoodworth.knbt.NbtCompound
import net.benwoodworth.knbt.buildNbtCompound
import net.minecraft.nbt.CompoundTag
import net.minecraft.network.codec.ByteBufCodecs.holder
import kotlin.properties.Delegates
import kotlin.text.toIntOrNull

class NestedNBTHolder<T : NBTHolder> internal constructor(private val onChange: () -> Unit)
{
	var value: T? by Delegates.observable(null) { _, _, _ -> onChange() }

	fun getOrSet(getter: () -> T): T = value ?: getter().also { value = it }

	/** Saves this again. Call it after changing a field inside [value], which isn't noticed otherwise. */
	fun touch() = onChange()

	@Suppress("UNCHECKED_CAST")
	internal fun loadFrom(compound: NbtCompound?, factory: (CompoundTag) -> NBTHolder?) {
		value = null
		compound ?: return
		val tag = compound.toMinecraft
		((factory(tag)?.also { it.loadFromTag(tag) }) as T?)?.let { value = it }
	}

	/**
	 * The contents, or `null` when there's no [value]. An empty tag wouldn't do: on loading, the factory
	 * would be called with it and either create a holder that was never there or fail on a missing field.
	 */
	internal fun toNbtCompoundOrNull(): NbtCompound?
	{
		val held = value ?: return null
		val tag = CompoundTag()
		held.saveToTag(tag)
		return tag.fromMinecraft
	}
}