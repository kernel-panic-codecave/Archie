package net.kernelpanicsoft.archie.transfer

import dev.architectury.fluid.FluidStack
import earth.terrarium.common_storage_lib.resources.ResourceStack
import earth.terrarium.common_storage_lib.resources.fluid.FluidResource
import earth.terrarium.common_storage_lib.resources.item.ItemResource
import earth.terrarium.common_storage_lib.storage.base.StorageSlot
import earth.terrarium.common_storage_lib.storage.base.UpdateManager
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.descriptors.buildClassSerialDescriptor
import kotlinx.serialization.descriptors.element
import kotlinx.serialization.descriptors.nullable
import kotlinx.serialization.encoding.CompositeDecoder
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.encoding.decodeStructure
import kotlinx.serialization.encoding.encodeStructure
import net.benwoodworth.knbt.NbtTag
import net.kernelpanicsoft.archie.serialization.SerializationManager
import net.kernelpanicsoft.archie.serialization.decodeFromNbtTagRootless
import net.kernelpanicsoft.archie.serialization.encodeToNbtTagRootless
import net.kernelpanicsoft.archie.serialization.kSerializer
import net.minecraft.world.item.Item
import java.util.function.Predicate
import kotlin.math.min

/**
 * A tank of an [ArchieFluidStorage].
 *
 * @param limit the most it holds
 * @param filter which fluids it accepts
 * @param onUpdate runs after each change
 */
@Serializable(with = ArchieFluidSlot.Serializer::class)
class ArchieFluidSlot(private val limit: Long, private val filter: Predicate<FluidResource> = Predicate { true }, private val onUpdate: () -> Unit = {}) : StorageSlot<FluidResource>, UpdateManager<NbtTag>
{
	private var resource: FluidResource = FluidResource.BLANK
	private var amount: Long = 0
	private var stack: FluidStack
		get()
		{
			if (resource.isBlank)
				return FluidStack.empty()
			return FluidStack.create(resource.type, amount)
		}
		set(value)
		{
			resource = FluidResource.of(value.fluid)
			amount = value.amount
			update()
		}

	private var resourceStack: ResourceStack<FluidResource>
		get()
		{
			return ResourceStack(resource, amount)
		}
		set(value)
		{
			resource = value.resource
			amount = value.amount
			update()
		}

	constructor(limit: Long, stack: FluidStack = FluidStack.empty(), filter: Predicate<FluidResource> = Predicate { true }, onUpdate: () -> Unit = {}) : this(limit, filter, onUpdate)
	{
		this.stack = stack
	}

	constructor(limit: Long, resourceStack: ResourceStack<FluidResource>, filter: Predicate<FluidResource> = Predicate { true }, onUpdate: () -> Unit = {}) : this(limit, filter, onUpdate)
	{
		this.resourceStack = resourceStack
	}

	/** The [FluidStack] currently held in this slot (a copy; mutate via [set]). */
	fun getFluid(): FluidStack = stack
	/** Replaces this slot's contents with [value]. */
	fun set(value: FluidStack)
	{
		stack = value
	}

	override fun insert(unit: FluidResource, amount: Long, simulate: Boolean): Long
	{
		if (!isResourceValid(unit)) return 0
		if (this.resource.isBlank())
		{
			val inserted = min(amount, limit)
			if (!simulate && inserted > 0)
			{
				this.resource = unit
				this.amount = inserted
				update()
			}
			return inserted
		} else if (holds(unit))
		{
			// A saved amount can be above the limit, if that was lowered since.
			val inserted = min(amount, limit - this.amount).coerceAtLeast(0)
			if (!simulate && inserted > 0)
			{
				this.amount += inserted
				update()
			}
			return inserted
		}
		return 0
	}

	override fun extract(unit: FluidResource, amount: Long, simulate: Boolean): Long
	{
		if (holds(unit))
		{
			val extracted = min(amount, this.amount)
			if (!simulate && extracted > 0)
			{
				this.amount -= extracted
				if (this.amount == 0L)
				{
					this.resource = FluidResource.BLANK
				}
				update()
			}
			return extracted
		}
		return 0
	}

	/**
	 * Whether this tank holds the same fluid as [unit], with the same components.
	 *
	 * Don't use `==`: [FluidResource] has no `equals`, so it would only match the same object, which it never is
	 * after loading or receiving a packet.
	 */
	private fun holds(unit: FluidResource): Boolean =
		resource.isOf(unit.type) && resource.componentsMatch(unit.dataPatch)

	override fun getLimit(resource: FluidResource): Long = limit

	override fun isResourceValid(unit: FluidResource): Boolean = filter.test(unit)

	override fun getResource(): FluidResource = resource

	override fun getAmount(): Long = amount

	/** Takes over the contents of [other], without calling [onUpdate]. */
	internal fun copyFrom(other: ArchieFluidSlot)
	{
		resource = other.resource
		amount = other.amount
	}

	override fun createSnapshot(): NbtTag
	{
		return SerializationManager.nbt.encodeToNbtTagRootless(serializer(), this)
	}

	override fun update()
	{
		onUpdate()
	}

	override fun readSnapshot(snapshot: NbtTag)
	{
		this.stack = SerializationManager.nbt.decodeFromNbtTagRootless(serializer(), snapshot).stack
	}

	/** Serializes an [ArchieFluidSlot] as its [limit] followed by its [ResourceStack] (or `null` when blank). */
	@OptIn(ExperimentalSerializationApi::class)
	object Serializer : KSerializer<ArchieFluidSlot>
	{
		private val surrogate = ResourceStack.FLUID_CODEC.kSerializer
		override val descriptor: SerialDescriptor = buildClassSerialDescriptor("ArchieFluidSlot") {
			element("limit", Long.serializer().descriptor)
			element("resourceStack", surrogate.descriptor.nullable)
		}

		override fun deserialize(decoder: Decoder): ArchieFluidSlot
		{
			return decoder.decodeStructure(descriptor)
			{
				var limit = 0L
				var resourceStack: ResourceStack<FluidResource>? = null
				while (true)
				{
					when (val index = decodeElementIndex(descriptor))
					{
						0 -> limit = decodeLongElement(descriptor, 0)
						1 -> resourceStack = decodeNullableSerializableElement(descriptor, 1, surrogate)
						CompositeDecoder.DECODE_DONE -> break
						else -> error("Unexpected index: $index")
					}
				}
				ArchieFluidSlot(limit, resourceStack ?: ResourceStack(FluidResource.BLANK, 0))
			}
		}

		override fun serialize(
			encoder: Encoder,
			value: ArchieFluidSlot
		)
		{
			encoder.encodeStructure(descriptor)
			{
				encodeLongElement(descriptor, 0, value.limit)
				encodeNullableSerializableElement(descriptor, 1, surrogate, value.resourceStack)
			}
		}
	}
}