package net.kernelpanicsoft.archie.transfer

import earth.terrarium.common_storage_lib.storage.base.UpdateManager
import earth.terrarium.common_storage_lib.storage.base.ValueStorage
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.descriptors.buildClassSerialDescriptor
import kotlinx.serialization.encoding.CompositeDecoder
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.encoding.decodeStructure
import kotlinx.serialization.encoding.encodeStructure
import net.benwoodworth.knbt.NbtTag
import net.kernelpanicsoft.archie.serialization.SerializationManager
import net.kernelpanicsoft.archie.serialization.decodeFromNbtTagRootless
import net.kernelpanicsoft.archie.serialization.encodeToNbtTagRootless
import kotlin.math.min

/**
 * An energy buffer that can be saved. Usually declared with
 * [energyField][net.kernelpanicsoft.archie.serialization.NBTHolder.energyField]. To let other mods use it,
 * call [exposeEnergyStorage][net.kernelpanicsoft.archie.transfer.exposeEnergyStorage].
 *
 * @param capacity the most it holds
 * @param onUpdate runs after each change
 */
@Serializable(with = ArchieEnergyStorage.Serializer::class)
class ArchieEnergyStorage(
	private var capacity: Long,
	private val onUpdate: () -> Unit = {},
) : ValueStorage, UpdateManager<NbtTag>
{
	private var amount: Long = 0

	/** The amount of energy currently stored. */
	override fun getStoredAmount(): Long = amount

	/** The maximum amount of energy this storage can hold. */
	override fun getCapacity(): Long = capacity

	override fun allowsInsertion(): Boolean = true

	override fun allowsExtraction(): Boolean = true

	/**
	 * Adds up to [amount].
	 *
	 * @param simulate only works out the result, without changing anything
	 * @return how much was added
	 */
	override fun insert(amount: Long, simulate: Boolean): Long
	{
		val inserted = min(amount, capacity - this.amount)
		if (inserted <= 0) return 0
		if (!simulate)
		{
			this.amount += inserted
			update()
		}
		return inserted
	}

	/**
	 * Removes up to [amount].
	 *
	 * @param simulate only works out the result, without changing anything
	 * @return how much was removed
	 */
	override fun extract(amount: Long, simulate: Boolean): Long
	{
		val extracted = min(amount, this.amount)
		if (extracted <= 0) return 0
		if (!simulate)
		{
			this.amount -= extracted
			update()
		}
		return extracted
	}

	/** Directly overwrites the stored amount, clamped to `0..`[getCapacity]. */
	fun set(amount: Long)
	{
		this.amount = amount.coerceIn(0, capacity)
		update()
	}

	/** Snapshots this storage's [getCapacity] and stored amount as an [NbtTag], for save/sync. */
	override fun createSnapshot(): NbtTag = SerializationManager.nbt.encodeToNbtTagRootless(serializer(), this)

	/**
	 * Loads a snapshot made by [createSnapshot]. The amount is limited to the capacity, in case the snapshot is
	 * broken or outdated.
	 */
	override fun readSnapshot(snapshot: NbtTag)
	{
		val decoded = SerializationManager.nbt.decodeFromNbtTagRootless(serializer(), snapshot)
		this.capacity = decoded.capacity.coerceAtLeast(0)
		this.amount = decoded.amount.coerceIn(0, this.capacity)
	}

	override fun update() = onUpdate()

	/** Serializes an [ArchieEnergyStorage] as its capacity followed by its stored amount. */
	object Serializer : KSerializer<ArchieEnergyStorage>
	{
		override val descriptor: SerialDescriptor = buildClassSerialDescriptor("ArchieEnergyStorage") {
			element("capacity", Long.serializer().descriptor)
			element("amount", Long.serializer().descriptor)
		}

		override fun deserialize(decoder: Decoder): ArchieEnergyStorage
		{
			return decoder.decodeStructure(descriptor)
			{
				var capacity = 0L
				var amount = 0L
				while (true)
				{
					when (val index = decodeElementIndex(descriptor))
					{
						0 -> capacity = decodeLongElement(descriptor, 0).coerceAtLeast(0)
						1 -> amount = decodeLongElement(descriptor, 1)
						CompositeDecoder.DECODE_DONE -> break
						else -> error("Unexpected index: $index")
					}
				}
				ArchieEnergyStorage(capacity).also { it.amount = amount.coerceIn(0, capacity) }
			}
		}

		override fun serialize(encoder: Encoder, value: ArchieEnergyStorage)
		{
			encoder.encodeStructure(descriptor)
			{
				encodeLongElement(descriptor, 0, value.capacity)
				encodeLongElement(descriptor, 1, value.amount)
			}
		}
	}
}
