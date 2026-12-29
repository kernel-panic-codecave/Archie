package net.kernelpanicsoft.archie.gui.blockentity

import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.compositionLocalOf
import kotlin.properties.PropertyDelegateProvider
import kotlin.properties.ReadWriteProperty
import kotlinx.serialization.serializer
import net.kernelpanicsoft.archie.gui.SyncedProperty
import net.kernelpanicsoft.archie.serialization.SerializationManager

/**
 * The synced fields of the block entity behind the current screen, or `null` if there isn't one.
 * [observeProperty] is the easier way to use it.
 */
val LocalBlockEntityState = compositionLocalOf<ComposeBlockEntityState?> { null }

/**
 * A [Sync][net.kernelpanicsoft.archie.serialization.Sync] field of the current screen's block entity, as
 * Compose state. It's found by the name of the property you delegate to it, and setting it also sends the new
 * value to the server.
 * ```kotlin
 * val burnTime by observeProperty { 0 }
 * Text(Component.literal("$burnTime"))
 * ```
 *
 * @param T the field's type
 * @param default the value until the server has sent one
 * @throws RuntimeException outside a block entity's screen
 */
@Composable
inline fun <reified T> observeProperty(noinline default: () -> T): PropertyDelegateProvider<Any?, ReadWriteProperty<Any?, T>> {
	val state = LocalBlockEntityState.current ?: throw RuntimeException("No block entity state available in composition")
	val serializer = SerializationManager.module.serializer<T>()
	return PropertyDelegateProvider { _, property ->
		SyncedProperty(state.observeProperty(property.name, serializer, default()), null is T, default)
	}
}

/**
 * [observeProperty] for a field with no sensible default, which is `null` until the server has sent a value.
 * ```kotlin
 * val energy by observeProperty<ArchieEnergyStorage>()
 * energy?.let { EnergyBar(it) }
 * ```
 */
@Composable
inline fun <reified T : Any> observeProperty(): PropertyDelegateProvider<Any?, ReadWriteProperty<Any?, T?>> {
	val state = LocalBlockEntityState.current ?: throw RuntimeException("No block entity state available in composition")
	val serializer = SerializationManager.module.serializer<T>()
	return PropertyDelegateProvider { _, property ->
		SyncedProperty<T?>(state.observeProperty(property.name, serializer), true) { null }
	}
}

/**
 * [observeProperty] for when the field's name isn't the property's, returning the state itself.
 *
 * @param T the field's type
 * @param propertyName the field's name, in camelCase or snake_case
 * @param initialValue the value until the server has sent one
 * @throws RuntimeException outside a block entity's screen
 */
@Composable
inline fun <reified T> observeProperty(
    propertyName: String,
    initialValue: T? = null,
): MutableState<T?> {
    val state = LocalBlockEntityState.current ?: throw RuntimeException("No block entity state available in composition")
    return state.observeProperty<T>(propertyName, SerializationManager.module.serializer(), initialValue)
}
