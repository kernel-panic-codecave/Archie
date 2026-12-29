package net.kernelpanicsoft.archie.serialization

import earth.terrarium.common_storage_lib.data.DataManagerRegistry
import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.serializer
import net.kernelpanicsoft.archie.config.toSnakeCase
import kotlin.properties.PropertyDelegateProvider
import kotlin.properties.ReadOnlyProperty

/**
 * Declares a mod's [ArchieDataAttachment]s. Extend it with an `object`, and call [init] when your mod
 * starts:
 * ```kotlin
 * object MyAttachments : AttachmentRegistry(MyMod.MOD_ID) {
 *     val mana by intAttachment(sync = true) { 0 }
 * }
 *
 * MyAttachments.init()
 * ```
 *
 * @param modId the mod the attachments are registered under
 */
abstract class AttachmentRegistry(modId: String)
{
	@PublishedApi
	internal val registry = DataManagerRegistry(modId)

	/**
	 * Declares an attachment, registered under the property's name in snake_case.
	 *
	 * @param serializer reads and writes the value
	 * @param sync sends changes to nearby players. Only works for entities and block entities, see
	 *   [ArchieDataAttachment].
	 * @param copyOnDeath keeps a player's value when they respawn
	 * @param itemComponent also allows it on item stacks, as a data component
	 * @param default the value for holders that have none
	 */
	fun <T : Any> attachment(
		serializer: KSerializer<T>,
		sync: Boolean = false,
		copyOnDeath: Boolean = false,
		itemComponent: Boolean = false,
		default: () -> T,
	): PropertyDelegateProvider<Any?, ReadOnlyProperty<Any?, ArchieDataAttachment<T>>> = PropertyDelegateProvider { _, property ->
		val builder = registry.builder(default).serialize(serializer.codec)
		// Data components always need a stream codec: Common Storage Lib passes it on even when it's null,
		// and registration then fails. Archie's own is used so that values are sent as CBOR like the rest.
		if (sync || itemComponent) builder.networkSerializer(serializer.streamCodec)
		if (copyOnDeath) builder.copyOnDeath()
		if (itemComponent) builder.withDataComponent()
		// Wrapped because an attachment is itself a property delegate. Returned directly, `by attachment(...)`
		// would give the property the value's type instead of the attachment's.
		val attachment = ArchieDataAttachmentImpl(builder.buildAndRegister(property.name.toSnakeCase()))
		ReadOnlyProperty { _, _ -> attachment }
	}

	fun booleanAttachment(sync: Boolean = false, copyOnDeath: Boolean = false, itemComponent: Boolean = false, default: () -> Boolean = { false }) =
		attachment(Boolean.serializer(), sync, copyOnDeath, itemComponent, default)
	fun byteAttachment(sync: Boolean = false, copyOnDeath: Boolean = false, itemComponent: Boolean = false, default: () -> Byte = { 0 }) =
		attachment(Byte.serializer(), sync, copyOnDeath, itemComponent, default)
	fun shortAttachment(sync: Boolean = false, copyOnDeath: Boolean = false, itemComponent: Boolean = false, default: () -> Short = { 0 }) =
		attachment(Short.serializer(), sync, copyOnDeath, itemComponent, default)
	fun intAttachment(sync: Boolean = false, copyOnDeath: Boolean = false, itemComponent: Boolean = false, default: () -> Int = { 0 }) =
		attachment(Int.serializer(), sync, copyOnDeath, itemComponent, default)
	fun longAttachment(sync: Boolean = false, copyOnDeath: Boolean = false, itemComponent: Boolean = false, default: () -> Long = { 0 }) =
		attachment(Long.serializer(), sync, copyOnDeath, itemComponent, default)
	fun floatAttachment(sync: Boolean = false, copyOnDeath: Boolean = false, itemComponent: Boolean = false, default: () -> Float = { 0.0f }) =
		attachment(Float.serializer(), sync, copyOnDeath, itemComponent, default)
	fun doubleAttachment(sync: Boolean = false, copyOnDeath: Boolean = false, itemComponent: Boolean = false, default: () -> Double = { 0.0 }) =
		attachment(Double.serializer(), sync, copyOnDeath, itemComponent, default)
	fun stringAttachment(sync: Boolean = false, copyOnDeath: Boolean = false, itemComponent: Boolean = false, default: () -> String = { "" }) =
		attachment(String.serializer(), sync, copyOnDeath, itemComponent, default)

	/** Registers the attachments. Call once when your mod starts. */
	fun init() = registry.init()
}

/** [AttachmentRegistry.attachment] with the serializer for [T] looked up for you. */
inline fun <reified T : Any> AttachmentRegistry.attachment(
	sync: Boolean = false,
	copyOnDeath: Boolean = false,
	itemComponent: Boolean = false,
	noinline default: () -> T,
): PropertyDelegateProvider<Any?, ReadOnlyProperty<Any?, ArchieDataAttachment<T>>> = attachment(SerializationManager.module.serializer<T>(), sync, copyOnDeath, itemComponent, default)
