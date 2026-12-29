package net.kernelpanicsoft.archie.serialization

import net.kernelpanicsoft.archie.transfer.ArchieEnergyStorage
import net.kernelpanicsoft.archie.transfer.ArchieFluidStorage
import net.kernelpanicsoft.archie.transfer.ArchieItemStorage
import dev.architectury.fluid.FluidStack
import earth.terrarium.common_storage_lib.resources.fluid.FluidResource
import earth.terrarium.common_storage_lib.resources.item.ItemResource
import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.serializer
import net.minecraft.nbt.CompoundTag
import net.minecraft.world.item.ItemStack
import java.util.function.Predicate
import kotlin.collections.listOf
import kotlin.properties.PropertyDelegateProvider
import kotlin.properties.ReadOnlyProperty
import kotlin.properties.ReadWriteProperty
import kotlin.reflect.full.memberProperties
import kotlin.reflect.jvm.isAccessible

/**
 * Fields stored as NBT, declared as delegated properties. Each is saved under its property's name in
 * snake_case.
 *
 * A block entity gets these by extending
 * [NBTBlockEntity][net.kernelpanicsoft.archie.block.entity.NBTBlockEntity]. For anything else, delegate
 * to [create], [item] or [fluid]:
 * ```kotlin
 * class BagData(stack: ItemStack) : NBTHolder by NBTHolder.item(stack) {
 *     var count by intField()
 *     var label by stringField { "default" }
 *     val items by itemField(9)
 *     val tank by fluidField(FluidStack.bucketAmount() * 4)
 *     val energy by energyField(10_000)
 * }
 * ```
 */
@Suppress("unused")
interface NBTHolder
{
	/**
	 * A read-write field of any serializable type.
	 *
	 * The value is decoded once and shared between reads, so don't mutate it: assign a new one.
	 *
	 * @param serializer reads and writes the value
	 * @param default the value used when nothing is stored, or what is stored can't be read
	 */
	fun <T> field(serializer: KSerializer<T>, default: () -> T): PropertyDelegateProvider<Any?, ReadWriteProperty<Any?, T>>

	/**
	 * A list field that saves on every change. Use [ObservableList.setAll] to replace many entries with a
	 * single save.
	 *
	 * @param serializer reads and writes one entry
	 * @param default the entries to start with
	 */
	fun <T> listField(serializer: KSerializer<T>, default: () -> List<T>): PropertyDelegateProvider<Any?, ReadOnlyProperty<Any?, ObservableList<T>>>
	/**
	 * A map field with string keys that saves on every change.
	 *
	 * @param serializer reads and writes one value
	 * @param default the entries to start with
	 */
	fun <T> mapField(serializer: KSerializer<T>, default: () -> Map<String, T>): PropertyDelegateProvider<Any?, ReadOnlyProperty<Any?, MutableMap<String, T>>>

	/**
	 * A map field whose values are [NBTHolder]s with fields of their own.
	 *
	 * @param factory creates the holder for a saved entry from that entry's tag, or returns `null` to
	 *   drop it. If entries come in several types, read a field that says which from the tag.
	 */
	fun <T : NBTHolder> nestedMapField(factory: (CompoundTag) -> T?): PropertyDelegateProvider<Any?, ReadOnlyProperty<Any?, NestedNBTHolderMap<T>>>

	/**
	 * A list field whose entries are [NBTHolder]s with fields of their own.
	 *
	 * @param factory see [nestedMapField]
	 */
	fun <T : NBTHolder> nestedListField(factory: (CompoundTag) -> T?): PropertyDelegateProvider<Any?, ReadOnlyProperty<Any?, NestedNBTHolderList<T>>>

	/**
	 * A field holding one [NBTHolder] or nothing.
	 *
	 * @param factory see [nestedMapField]
	 */
	fun <T : NBTHolder> nestedField(factory: (CompoundTag) -> T?): PropertyDelegateProvider<Any?, ReadOnlyProperty<Any?, NestedNBTHolder<T>>>

	/**
	 * An item storage that saves on every change.
	 *
	 * @param size the number of slots
	 * @param filter which items may be inserted
	 * @param onUpdate runs after each change, once it has been saved
	 */
	fun itemField(size: Int, filter: Predicate<ItemResource> = Predicate { true }, onUpdate: (() -> Unit)? = null): PropertyDelegateProvider<Any?, ReadOnlyProperty<Any?, ArchieItemStorage>>

	/**
	 * A map of item storages with string keys. Changes to the map and to any storage in it are saved.
	 *
	 * @param size the number of slots in each storage
	 * @param filter which items may be inserted
	 * @param onUpdate runs after any change to the map or a storage in it
	 */
	fun itemMapField(size: Int, filter: Predicate<ItemResource> = Predicate { true }, onUpdate: (() -> Unit)? = null): PropertyDelegateProvider<Any?, ReadOnlyProperty<Any?, ArchieStorageMap<ArchieItemStorage>>>

	/** A list of item storages. See [itemMapField] for the parameters. */
	fun itemListField(size: Int, filter: Predicate<ItemResource> = Predicate { true }, onUpdate: (() -> Unit)? = null): PropertyDelegateProvider<Any?, ReadOnlyProperty<Any?, ArchieStorageList<ArchieItemStorage>>>

	/**
	 * A fluid storage that saves on every change.
	 *
	 * @param limit the most each tank holds
	 * @param size the number of tanks
	 * @param filter which fluids may be inserted
	 * @param onUpdate runs after each change, once it has been saved
	 */
	fun fluidField(limit: Long, size: Int = 1, filter: Predicate<FluidResource> = Predicate { true }, onUpdate: (() -> Unit)? = null): PropertyDelegateProvider<Any?, ReadOnlyProperty<Any?, ArchieFluidStorage>>

	/**
	 * A map of fluid storages with string keys. Changes to the map and to any storage in it are saved.
	 *
	 * @param limit the most each tank holds
	 * @param size the number of tanks in each storage
	 * @param filter which fluids may be inserted
	 * @param onUpdate runs after any change to the map or a storage in it
	 */
	fun fluidMapField(limit: Long, size: Int = 1, filter: Predicate<FluidResource> = Predicate { true }, onUpdate: (() -> Unit)? = null): PropertyDelegateProvider<Any?, ReadOnlyProperty<Any?, ArchieStorageMap<ArchieFluidStorage>>>

	/** A list of fluid storages. See [fluidMapField] for the parameters. */
	fun fluidListField(limit: Long, size: Int = 1, filter: Predicate<FluidResource> = Predicate { true }, onUpdate: (() -> Unit)? = null): PropertyDelegateProvider<Any?, ReadOnlyProperty<Any?, ArchieStorageList<ArchieFluidStorage>>>

	/**
	 * An energy storage that saves on every change.
	 *
	 * @param capacity the most it holds
	 * @param onUpdate runs after each change, once it has been saved
	 */
	fun energyField(capacity: Long, onUpdate: (() -> Unit)? = null): PropertyDelegateProvider<Any?, ReadOnlyProperty<Any?, ArchieEnergyStorage>>

	/**
	 * A map of energy storages with string keys. Changes to the map and to any storage in it are saved.
	 *
	 * @param capacity the most each storage holds
	 * @param onUpdate runs after any change to the map or a storage in it
	 */
	fun energyMapField(capacity: Long, onUpdate: (() -> Unit)? = null): PropertyDelegateProvider<Any?, ReadOnlyProperty<Any?, ArchieStorageMap<ArchieEnergyStorage>>>

	/** A list of energy storages. See [energyMapField] for the parameters. */
	fun energyListField(capacity: Long, onUpdate: (() -> Unit)? = null): PropertyDelegateProvider<Any?, ReadOnlyProperty<Any?, ArchieStorageList<ArchieEnergyStorage>>>

	fun booleanField(default: () -> Boolean = { false }): PropertyDelegateProvider<Any?, ReadWriteProperty<Any?, Boolean>> = field(Boolean.serializer(), default)
	fun byteField(default: () -> Byte = { 0 }): PropertyDelegateProvider<Any?, ReadWriteProperty<Any?, Byte>> = field(Byte.serializer(), default)
	fun ubyteField(default: () -> UByte = { 0u }): PropertyDelegateProvider<Any?, ReadWriteProperty<Any?, UByte>> = field(UByte.serializer(), default)
	fun shortField(default: () -> Short = { 0 }): PropertyDelegateProvider<Any?, ReadWriteProperty<Any?, Short>> = field(Short.serializer(), default)
	fun ushortField(default: () -> UShort = { 0u }): PropertyDelegateProvider<Any?, ReadWriteProperty<Any?, UShort>> = field(UShort.serializer(), default)
	fun intField(default: () -> Int = { 0 }): PropertyDelegateProvider<Any?, ReadWriteProperty<Any?, Int>> = field(Int.serializer(), default)
	fun uintField(default: () -> UInt = { 0u }): PropertyDelegateProvider<Any?, ReadWriteProperty<Any?, UInt>> = field(UInt.serializer(), default)
	fun longField(default: () -> Long = { 0 }): PropertyDelegateProvider<Any?, ReadWriteProperty<Any?, Long>> = field(Long.serializer(), default)
	fun ulongField(default: () -> ULong = { 0u }): PropertyDelegateProvider<Any?, ReadWriteProperty<Any?, ULong>> = field(ULong.serializer(), default)
	fun floatField(default: () -> Float = { 0.0f }): PropertyDelegateProvider<Any?, ReadWriteProperty<Any?, Float>> = field(Float.serializer(), default)
	fun doubleField(default: () -> Double = { 0.0 }): PropertyDelegateProvider<Any?, ReadWriteProperty<Any?, Double>> = field(Double.serializer(), default)
	fun stringField(default: () -> String = { "" }): PropertyDelegateProvider<Any?, ReadWriteProperty<Any?, String>> = field(String.serializer(), default)

	/** Replaces every field's value with what's in [compoundTag]. */
	fun loadFromTag(compoundTag: CompoundTag)

	/** Writes every field into [compoundTag]. */
	fun saveToTag(compoundTag: CompoundTag)

	/** A tag with only the fields marked [Sync], for sending to clients. */
	fun getSyncTag(): CompoundTag

	/**
	 * Sets the stored value of one field by name, without going through its property. For a storage, its contents are
	 * replaced with those of [value].
	 *
	 * @param propertyName the name it's saved under, in snake_case
	 * @param serializer writes the value
	 */
	fun <T> updateProperty(propertyName: String, serializer: KSerializer<T>, value: T)

	companion object
	{
		/** A holder that isn't tied to anything. Save and load it with [saveToTag] and [loadFromTag]. */
		fun create(): NBTHolder = NBTHolderImpl()

		/** A holder that keeps its fields on [stack]. */
		fun item(stack: ItemStack): NBTHolder = ItemStackNBTHolderImpl(stack)

		/** Runs [block] on a holder for [stack] and returns its result. */
		fun <R> item(stack: ItemStack, block: NBTHolder.() -> R): R
		{
			return item(stack).block()
		}

		/** A holder that keeps its fields on [stack]. */
		fun fluid(stack: FluidStack): NBTHolder = FluidStackNBTHolderImpl(stack)

		/** Runs [block] on a holder for [stack] and returns its result. */
		fun <R> fluid(stack: FluidStack, block: NBTHolder.() -> R): R
		{
			return fluid(stack).block()
		}
	}
}

/** [NBTHolder.field] with the serializer for [T] looked up for you. */
inline fun <reified T> NBTHolder.field(noinline default: () -> T): PropertyDelegateProvider<Any?, ReadWriteProperty<Any?, T>> = field(SerializationManager.module.serializer<T>(), default)
/** [NBTHolder.listField] with the serializer for [T] looked up for you. */
inline fun <reified T> NBTHolder.listField(noinline default: () -> List<T>): PropertyDelegateProvider<Any?, ReadOnlyProperty<Any?, MutableList<T>>> = listField(SerializationManager.module.serializer<T>(), default)
/** [NBTHolder.mapField] with the serializer for [T] looked up for you. */
inline fun <reified T> NBTHolder.mapField(noinline default: () -> Map<String, T>): PropertyDelegateProvider<Any?, ReadOnlyProperty<Any?, MutableMap<String, T>>> = mapField(SerializationManager.module.serializer<T>(), default)