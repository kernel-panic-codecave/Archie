package net.kernelpanicsoft.archie.gui.blockentity

import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.KSerializer
import net.kernelpanicsoft.archie.config.toSnakeCase
import net.kernelpanicsoft.archie.networking.ArchieNetworkChannel
import net.minecraft.core.BlockPos

/**
 * The client's copy of a block entity's synced fields, as Compose state. Fields go by the snake_case
 * name they're saved under.
 *
 * @param pos the block entity's position
 */
class ComposeBlockEntityState(
    val pos: BlockPos,
) {
    /** The state of each field. */
    val propertyStates = mutableMapOf<String, MutableState<Any?>>()

    /** The serializer of each field that has been observed. */
    val propertySerializers = mutableMapOf<String, KSerializer<out Any>>()

    /** Values received before their field was observed, which can't be decoded without its serializer. */
    private val undecoded = mutableMapOf<String, BlockEntityStatePacket.SerializedValue>()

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
        @Suppress("UNCHECKED_CAST")
        val received = undecoded.remove(key)?.deserialize(serializer as KSerializer<out Any>) as T?
        return getOrCreateState(key, received ?: initialValue)
    }

    /** State that sends its value to the server when set. */
    class PropertyState<T>(private val state: ComposeBlockEntityState, private val propertyName: String, internal val mutableState: MutableState<T>) : MutableState<T> by mutableState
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
        val serializer = propertySerializers[propertyName]
        if (serializer == null && value is BlockEntityStatePacket.SerializedValue.CBORValue) {
            undecoded[propertyName] = value
            return
        }
        val deserializedValue = value.deserialize(serializer)
        // Set underneath the PropertyState: setting its own value would send this straight back to the
        // server, over whatever the field has become since.
        (getOrCreateState<Any?>(propertyName, deserializedValue) as PropertyState<Any?>).mutableState.value = deserializedValue
    }

    /** Sends a value to the server. Does nothing if the field has never been observed. */
    fun <T> sendUpdatedProperty(propertyName: String, value: T) {
        val serializer = typedSerializer<T>(propertyName) ?: run {
            println("No serializer found for property $propertyName. Cannot send update to server.")
            return
        }

        val serializedValue = value.toSerializedValue(serializer)
        val packet = BlockEntityUpdatePacket.singleUpdate(pos, propertyName, serializedValue)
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

    /** Forgets every field. */
    fun clear() {
        propertyStates.clear()
    }

    /** The current value of every field. */
    fun getAllProperties(): Map<String, Any?> {
        return propertyStates.mapValues { (_, state) -> state.value }
    }
}
