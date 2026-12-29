package net.kernelpanicsoft.archie.gui.blockentity

import kotlinx.serialization.KSerializer
import kotlinx.serialization.ExperimentalSerializationApi
import net.kernelpanicsoft.archie.block.entity.NBTBlockEntity
import net.kernelpanicsoft.archie.gui.ComposeBlockContainerMenu
import net.kernelpanicsoft.archie.networking.ArchieNetworkChannel
import net.kernelpanicsoft.archie.serialization.SerializationManager
import net.kernelpanicsoft.archie.serialization.isForStorage
import net.minecraft.core.BlockPos
import net.minecraft.server.level.ServerLevel
import net.minecraft.world.level.block.Block
import java.util.concurrent.ConcurrentHashMap

/** The client's state for each block entity. */
private val clientBlockEntityStates = ConcurrentHashMap<String, ComposeBlockEntityState>()

/** The client's state for the block entity at [pos], created if needed. */
fun getOrCreateBlockEntityState(pos: BlockPos): ComposeBlockEntityState {
    val key = "${pos.x}_${pos.y}_${pos.z}"
    return clientBlockEntityStates.computeIfAbsent(key) {
        ComposeBlockEntityState(pos)
    }
}

/** Forgets the client's state for the block entity at [pos]. */
fun removeBlockEntityState(pos: BlockPos) {
    val key = "${pos.x}_${pos.y}_${pos.z}"
    clientBlockEntityStates.remove(key)
}

/**
 * Handles the packets that keep block entity fields in sync: [BlockEntityStatePacket] on the client
 * and [BlockEntityUpdatePacket] on the server. The server ignores edits from players who don't have the block
 * entity's menu open, and edits to storages.
 */
object BlockEntityStatePacketRegistry {
    /** Registers both handlers with [ArchieNetworkChannel]. */
    fun register() {
        ArchieNetworkChannel.clientbound<BlockEntityStatePacket> { packet, context ->
            val state = getOrCreateBlockEntityState(packet.pos)
            packet.updates.forEach { (propertyName, value) ->
                state.updateProperty(propertyName, value)
            }
        }

        ArchieNetworkChannel.serverbound<BlockEntityUpdatePacket> { packet, context ->
            val player = context.player
            val level = player.level() as? ServerLevel ?: return@serverbound
            val blockEntity = level.getBlockEntity(packet.pos) as? NBTBlockEntity ?: return@serverbound
            // Anyone can send this packet, so only accept it from a player who has the menu open.
            val menu = player.containerMenu as? ComposeBlockContainerMenu<*, *> ?: return@serverbound
            if (!menu.isFor(blockEntity) || !menu.stillValid(player)) return@serverbound
            val container = BlockEntityStateManager.getContainer(blockEntity) ?: return@serverbound

            var changed = false
            packet.updates.forEach { (propertyName, serializedValue) ->
                val serializer = container.propertySerializers[propertyName] ?: return@forEach
                if (!serializer.accepts(serializedValue)) {
                    // The player's screen already shows the new value, so send the real one.
                    container.markDirty(propertyName)
                    return@forEach
                }
                val value = serializedValue.deserialize(serializer)
                @Suppress("UNCHECKED_CAST")
                blockEntity.updateProperty(propertyName, serializer as KSerializer<Any?>, value)
                container.updateProperty(propertyName, value)
                changed = true
            }
            if (changed) {
                blockEntity.setChanged()
                level.sendBlockUpdated(blockEntity.blockPos, blockEntity.blockState, blockEntity.blockState, Block.UPDATE_ALL)
            }
        }
    }
}

/**
 * Whether a client may set a field with this serializer to [value]. Never for a storage, as a modified client could
 * then create items, and `null` only if the field can be.
 */
internal fun KSerializer<*>.accepts(value: BlockEntityStatePacket.SerializedValue): Boolean =
    !isForStorage && (value !is BlockEntityStatePacket.SerializedValue.NullValue || descriptor.isNullable)

/** The value this carries. Without a [serializer], CBOR is returned as its bytes. */
@OptIn(ExperimentalSerializationApi::class)
internal fun BlockEntityStatePacket.SerializedValue.deserialize(serializer: KSerializer<out Any>? = null): Any? = when (this) {
    is BlockEntityStatePacket.SerializedValue.IntValue -> this.value
    is BlockEntityStatePacket.SerializedValue.StringValue -> this.value
    is BlockEntityStatePacket.SerializedValue.BooleanValue -> this.value
    is BlockEntityStatePacket.SerializedValue.FloatValue -> this.value
    is BlockEntityStatePacket.SerializedValue.DoubleValue -> this.value
    is BlockEntityStatePacket.SerializedValue.LongValue -> this.value
    is BlockEntityStatePacket.SerializedValue.ByteValue -> this.value
    is BlockEntityStatePacket.SerializedValue.NullValue -> null
    is BlockEntityStatePacket.SerializedValue.CBORValue -> {
        if (serializer != null) {
            SerializationManager.cbor.decodeFromByteArray(serializer, this.value)
        } else {
            this.value
        }
    }
}

/**
 * This value in the form it's sent in.
 *
 * @param serializer used for types that don't have a form of their own
 */
@Suppress("UNCHECKED_CAST")
@OptIn(ExperimentalSerializationApi::class)
fun <T> T?.toSerializedValue(serializer: KSerializer<T>): BlockEntityStatePacket.SerializedValue = when (this) {
    null -> BlockEntityStatePacket.SerializedValue.NullValue
    is Int -> BlockEntityStatePacket.SerializedValue.IntValue(this)
    is String -> BlockEntityStatePacket.SerializedValue.StringValue(this)
    is Boolean -> BlockEntityStatePacket.SerializedValue.BooleanValue(this)
    is Float -> BlockEntityStatePacket.SerializedValue.FloatValue(this)
    is Double -> BlockEntityStatePacket.SerializedValue.DoubleValue(this)
    is Long -> BlockEntityStatePacket.SerializedValue.LongValue(this)
    is Byte -> BlockEntityStatePacket.SerializedValue.ByteValue(this)
    is ByteArray -> BlockEntityStatePacket.SerializedValue.CBORValue(this)
    else -> BlockEntityStatePacket.SerializedValue.CBORValue(SerializationManager.cbor.encodeToByteArray(serializer, this))
}
