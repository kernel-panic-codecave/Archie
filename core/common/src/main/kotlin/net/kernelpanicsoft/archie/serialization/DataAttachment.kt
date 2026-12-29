package net.kernelpanicsoft.archie.serialization

import kotlin.properties.ReadWriteProperty
import kotlin.reflect.KProperty

/**
 * Data attached to objects you don't own, such as players or item stacks. Declare one in an
 * [AttachmentRegistry] and use it as a delegate for an extension property:
 * ```kotlin
 * object MyAttachments : AttachmentRegistry(MyMod.MOD_ID) {
 *     val mana by intAttachment(sync = true) { 0 }
 * }
 *
 * var Entity.mana: Int by MyAttachments.mana
 *
 * // When your mod starts:
 * MyAttachments.init()
 * ```
 *
 * One attachment serves every holder. The value is stored on the holder itself.
 *
 * ### Holders
 * - `Entity` and `BlockEntity`.
 * - `ServerLevel`, but `sync` does nothing there: Common Storage Lib only sends changes for entities
 *   and block entities.
 * - `ItemStack`, if declared with `itemComponent = true`. It's stored as a data component, which
 *   Minecraft sends along with the stack whether or not `sync` is set. Without `itemComponent`, using
 *   a stack throws [NullPointerException].
 *
 * Anything else throws [IllegalArgumentException].
 *
 * ### Unset values
 * On everything except item stacks, reading an unset value stores the default. After that [has]
 * returns `true`, so call it before [get] if you need to know.
 */
interface ArchieDataAttachment<T> : ReadWriteProperty<Any?, T>
{
	/** [holder]'s value, or the default if it has none. Except on item stacks, the default is then stored. */
	fun get(holder: Any): T

	/**
	 * [holder]'s value.
	 *
	 * @throws RuntimeException if it was never set. The exact type depends on the loader.
	 */
	fun getOrThrow(holder: Any): T

	/** [holder]'s value, after setting it to [default] if it has none. */
	fun getOrCreate(holder: Any, default: T): T

	/** Sets [holder]'s value and returns it. */
	fun set(holder: Any, value: T): T

	/**
	 * Removes [holder]'s value, so that [get] returns the default again.
	 *
	 * @return the removed value. If there was none this can be `null` despite its type, so check [has] first.
	 */
	fun remove(holder: Any): T

	/** Whether [holder] has a stored value. */
	fun has(holder: Any): Boolean

	/** Replaces [holder]'s value with what [block] makes of it, and returns the new value. */
	fun modify(holder: Any, block: (T) -> T): T

	override operator fun getValue(thisRef: Any?, property: KProperty<*>): T =
		get(thisRef ?: throw IllegalStateException("${property.name} has no receiver to read a data attachment from - it can't be a top-level property"))

	override operator fun setValue(thisRef: Any?, property: KProperty<*>, value: T)
	{
		set(thisRef ?: throw IllegalStateException("${property.name} has no receiver to write a data attachment to - it can't be a top-level property"), value)
	}
}
