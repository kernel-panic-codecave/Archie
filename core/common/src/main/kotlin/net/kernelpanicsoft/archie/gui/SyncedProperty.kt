package net.kernelpanicsoft.archie.gui

import androidx.compose.runtime.MutableState
import kotlin.properties.ReadWriteProperty
import kotlin.reflect.KProperty

/**
 * Delegates a property to synced state, reading as [default] while there is no value.
 *
 * @param state the state behind the property
 * @param nullable whether `null` is a value of [T] rather than the lack of one
 * @param default the value until the server has sent one
 */
@PublishedApi
internal class SyncedProperty<T>(
	private val state: MutableState<T?>,
	private val nullable: Boolean,
	private val default: () -> T,
) : ReadWriteProperty<Any?, T> {
	@Suppress("UNCHECKED_CAST")
	override fun getValue(thisRef: Any?, property: KProperty<*>): T {
		val value = state.value
		return if (value == null && !nullable) default() else value as T
	}

	override fun setValue(thisRef: Any?, property: KProperty<*>, value: T) {
		state.value = value
	}
}
