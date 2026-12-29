package net.kernelpanicsoft.archie.gui.blockentity

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import net.kernelpanicsoft.archie.serialization.SerializationManager
import net.kernelpanicsoft.archie.serialization.serializers.SBlockPos
import net.minecraft.core.BlockPos

/**
 * Tells a client about changed fields of a block entity.
 *
 * @property pos the block entity's position
 * @property updates the new values by field name
 * @property timestamp the server tick it was made on
 */
@Serializable
data class BlockEntityStatePacket(
    val pos: SBlockPos,
    val updates: Map<String, SerializedValue> = emptyMap(),
    val timestamp: Long = 0,
) {
    /** A field's value in a packet. Simple types are sent as they are and everything else as CBOR. */
    @Serializable
    sealed class SerializedValue {
        @Serializable
        data class IntValue(val value: Int) : SerializedValue()

        @Serializable
        data class StringValue(val value: String) : SerializedValue()

        @Serializable
        data class BooleanValue(val value: Boolean) : SerializedValue()

        @Serializable
        data class FloatValue(val value: Float) : SerializedValue()

        @Serializable
        data class DoubleValue(val value: Double) : SerializedValue()

        @Serializable
        data class LongValue(val value: Long) : SerializedValue()

        @Serializable
        data class ByteValue(val value: Byte) : SerializedValue()





        @Serializable
        data class CBORValue(val value: ByteArray) : SerializedValue()
        {
	        override fun equals(other: Any?): Boolean
	        {
		        if (this === other) return true
		        if (javaClass != other?.javaClass) return false

		        other as CBORValue

                return value.contentEquals(other.value)
            }

	        override fun hashCode(): Int
	        {
		        return value.contentHashCode()
	        }
        }

	    @Serializable
        object NullValue : SerializedValue()
    }

    companion object {
        /** A packet with a single field. */
        fun singleUpdate(
            pos: BlockPos,
            propertyName: String,
            value: SerializedValue,
            timestamp: Long = 0,
        ): BlockEntityStatePacket = BlockEntityStatePacket(
            pos = pos,
            updates = mapOf(propertyName to value),
            timestamp = timestamp,
        )
    }
}
