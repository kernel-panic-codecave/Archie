package net.kernelpanicsoft.archie.serialization

import earth.terrarium.common_storage_lib.storage.base.UpdateManager
import kotlinx.serialization.KSerializer
import net.benwoodworth.knbt.NbtTag
import net.kernelpanicsoft.archie.transfer.ArchieEnergyStorage
import net.kernelpanicsoft.archie.transfer.ArchieFluidStorage
import net.kernelpanicsoft.archie.transfer.ArchieItemStorage

/** Whether this is the serializer of a storage. The server doesn't let clients change those. */
internal val KSerializer<*>.isForStorage: Boolean
	get() = this === ArchieItemStorage.serializer() || this === ArchieFluidStorage.serializer() || this === ArchieEnergyStorage.serializer()

/** Copies the contents of [value], a storage of the same type, into this one and reports the change. */
internal fun UpdateManager<NbtTag>.replaceContents(value: Any?)
{
	require(value != null && value::class == this::class) { "Expected a ${this::class.simpleName}, got $value" }
	@Suppress("UNCHECKED_CAST")
	readSnapshot((value as UpdateManager<NbtTag>).createSnapshot())
	update()
}

/** Stores a value under [name], or removes it if it's `null`, as setting the field does. */
internal fun <T> MutableMap<String, NbtTag>.putEncoded(name: String, serializer: KSerializer<T>, value: T)
{
	if (value == null) remove(name)
	else this[name] = SerializationManager.nbt.encodeToNbtTagRootless(serializer, value)
}
