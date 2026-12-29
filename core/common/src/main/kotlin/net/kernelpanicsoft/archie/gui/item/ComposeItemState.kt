package net.kernelpanicsoft.archie.gui.item

import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import kotlinx.serialization.KSerializer
import net.kernelpanicsoft.archie.config.toSnakeCase
import net.kernelpanicsoft.archie.gui.blockentity.BlockEntityStatePacket
import net.kernelpanicsoft.archie.gui.blockentity.deserialize
import net.kernelpanicsoft.archie.gui.blockentity.toSerializedValue
import net.kernelpanicsoft.archie.networking.ArchieNetworkChannel

/**
 * An item menu's synced fields, as Compose state. Fields go by the snake_case name they're saved under.
 *
 * @param containerId the menu's container id
 */
class ComposeItemState(
	val containerId: Int,
) {
	/** The state of each field. */
	val propertyStates = mutableMapOf<String, MutableState<Any?>>()

	/** The serializer of each known field. */
	val propertySerializers = mutableMapOf<String, KSerializer<out Any>>()

	@Suppress("UNCHECKED_CAST")
	private fun <T> anySerializer(serializer: KSerializer<T>): KSerializer<out Any> = serializer as KSerializer<out Any>

	@Suppress("UNCHECKED_CAST")
	private fun <T> typedSerializer(propertyName: String): KSerializer<T>? = propertySerializers[propertyName] as? KSerializer<T>

	@Suppress("UNCHECKED_CAST")
	private fun <T> getOrCreateState(propertyName: String, initialValue: T?): MutableState<T?> {
		return propertyStates.computeIfAbsent(propertyName) {
			PropertyState(this, propertyName, mutableStateOf(initialValue)) as MutableState<Any?>
		} as MutableState<T?>
	}

	/**
	 * The state of a field, created if needed. Setting its value also sends it to the server.
	 *
	 * @param propertyName the field's name, in camelCase or snake_case
	 * @param serializer reads and writes the field's type
	 * @param initialValue the value until the server has sent one
	 */
	fun <T> observeProperty(
		propertyName: String,
		serializer: KSerializer<T>,
		initialValue: T? = null,
	): MutableState<T?> {
		val key = propertyName.toSnakeCase()
		propertySerializers[key] = anySerializer(serializer)
		return getOrCreateState(key, initialValue)
	}

	/** State that sends its value to the server when set. */
	class PropertyState<T>(private val state: ComposeItemState, private val propertyName: String, internal val mutableState: MutableState<T>) : MutableState<T> by mutableState
	{
		override var value: T
			get() = mutableState.value
			set(value)
			{
				mutableState.value = value
				state.sendUpdatedProperty(propertyName, value)
			}
	}

	/** Applies a value received from the server. */
	fun updateProperty(propertyName: String, value: BlockEntityStatePacket.SerializedValue) {
		val deserializedValue = value.deserialize(propertySerializers[propertyName])
		// Set underneath the PropertyState: setting its own value would send this straight back to the
		// server, over whatever the field has become since.
		(getOrCreateState<Any?>(propertyName, deserializedValue) as PropertyState<Any?>).mutableState.value = deserializedValue
	}

	/** Sends a value to the server. Does nothing if the field has no known serializer. */
	fun <T> sendUpdatedProperty(propertyName: String, value: T) {
		val serializer = typedSerializer<T>(propertyName) ?: run {
			println("No serializer found for property $propertyName. Cannot send update to server.")
			return
		}

		val serializedValue = value.toSerializedValue(serializer)
		val packet = ItemUpdatePacket.singleUpdate(containerId, propertyName, serializedValue)
		ArchieNetworkChannel.toServer(packet)
	}

	/** The current value of a field, or `null` if there is none. */
	fun getProperty(propertyName: String): Any? {
		return propertyStates[propertyName]?.value
	}

	/** The current value of a field, or `null` if there is none. The type isn't checked. */
	@Suppress("UNCHECKED_CAST")
	fun <T : Any> getPropertyTyped(propertyName: String): T? {
		return propertyStates[propertyName]?.value as? T
	}

	/** The current value of every field. */
	fun getAllProperties(): Map<String, Any?> {
		return propertyStates.mapValues { (_, state) -> state.value }
	}
}
