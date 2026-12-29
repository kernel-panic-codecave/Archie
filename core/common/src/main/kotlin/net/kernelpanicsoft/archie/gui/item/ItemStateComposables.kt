package net.kernelpanicsoft.archie.gui.item

import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.compositionLocalOf
import kotlin.properties.PropertyDelegateProvider
import kotlin.properties.ReadWriteProperty
import kotlinx.serialization.serializer
import net.kernelpanicsoft.archie.gui.SyncedProperty
import net.kernelpanicsoft.archie.serialization.SerializationManager

/**
 * The synced fields of the current item menu, or `null` if the screen isn't for one.
 * [observeItemProperty] is the easier way to use it.
 */
val LocalItemState = compositionLocalOf<ComposeItemState?> { null }

/**
 * A [Sync][net.kernelpanicsoft.archie.serialization.Sync] field of the current item menu, as Compose
 * state. It's found by the name of the property you delegate to it, and setting it also sends the new
 * value to the server.
 * ```kotlin
 * val progress by observeItemProperty { 0 }
 * Text(Component.literal("$progress"))
 * ```
 *
 * @param T the field's type
 * @param default the value until the server has sent one
 * @throws RuntimeException outside an item menu's screen
 */
@Composable
inline fun <reified T> observeItemProperty(noinline default: () -> T): PropertyDelegateProvider<Any?, ReadWriteProperty<Any?, T>> {
	val state = LocalItemState.current ?: throw RuntimeException("No item container state available in composition")
	val serializer = SerializationManager.module.serializer<T>()
	return PropertyDelegateProvider { _, property ->
		SyncedProperty(state.observeProperty(property.name, serializer, default()), null is T, default)
	}
}

/**
 * [observeItemProperty] for a field with no sensible default, which is `null` until the server has sent a value.
 * ```kotlin
 * val energy by observeItemProperty<ArchieEnergyStorage>()
 * energy?.let { EnergyBar(it) }
 * ```
 */
@Composable
inline fun <reified T : Any> observeItemProperty(): PropertyDelegateProvider<Any?, ReadWriteProperty<Any?, T?>> {
	val state = LocalItemState.current ?: throw RuntimeException("No item container state available in composition")
	val serializer = SerializationManager.module.serializer<T>()
	return PropertyDelegateProvider { _, property ->
		SyncedProperty<T?>(state.observeProperty(property.name, serializer), true) { null }
	}
}

/**
 * [observeItemProperty] for when the field's name isn't the property's, returning the state itself.
 *
 * @param T the field's type
 * @param propertyName the field's name, in camelCase or snake_case
 * @param initialValue the value until the server has sent one
 * @throws RuntimeException outside an item menu's screen
 */
@Composable
inline fun <reified T> observeItemProperty(
	propertyName: String,
	initialValue: T? = null,
): MutableState<T?> {
	val state = LocalItemState.current ?: throw RuntimeException("No item container state available in composition")
	return state.observeProperty<T>(propertyName, SerializationManager.module.serializer(), initialValue)
}
