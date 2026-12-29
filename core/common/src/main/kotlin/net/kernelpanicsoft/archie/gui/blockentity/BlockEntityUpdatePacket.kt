package net.kernelpanicsoft.archie.gui.blockentity

import kotlinx.serialization.Serializable
import net.kernelpanicsoft.archie.serialization.serializers.SBlockPos
import net.minecraft.core.BlockPos

/**
 * Asks the server to change fields of a block entity.
 *
 * @property pos the block entity's position
 * @property updates the new values by field name
 */
@Serializable
data class BlockEntityUpdatePacket(
    val pos: SBlockPos,
    val updates: Map<String, BlockEntityStatePacket.SerializedValue>,
) {
    companion object {
        /** A packet with a single field. */
        fun singleUpdate(
            pos: BlockPos,
            propertyName: String,
            value: BlockEntityStatePacket.SerializedValue,
        ): BlockEntityUpdatePacket = BlockEntityUpdatePacket(
            pos = pos,
            updates = mapOf(propertyName to value),
        )
    }
}
