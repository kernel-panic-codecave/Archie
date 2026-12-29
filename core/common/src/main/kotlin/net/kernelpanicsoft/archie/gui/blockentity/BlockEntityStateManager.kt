package net.kernelpanicsoft.archie.gui.blockentity

import dev.architectury.event.events.common.TickEvent
import net.kernelpanicsoft.archie.networking.ArchieNetworkChannel
import net.minecraft.core.BlockPos
import net.minecraft.server.level.ServerLevel
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.level.block.entity.BlockEntity
import java.util.concurrent.ConcurrentHashMap

/**
 * Sends block entities' synced fields to the players who have their screens open, once a tick. Server
 * side only.
 */
object BlockEntityStateManager {
    /** Tracked block entities by [getKey]. */
    private val trackedEntities = ConcurrentHashMap<String, BlockEntityStateContainer>()

    /** The players watching each block entity, by [getKey]. */
    private val trackedPlayers = ConcurrentHashMap<String, MutableSet<ServerPlayer>>()

    /** Starts syncing every server tick. Call once during mod init. */
    fun init() {
        TickEvent.SERVER_POST.register {
            syncDirtyEntities(it.tickCount.toLong())
        }

    }

    /** Starts tracking [blockEntity], or returns the container it already has. */
    fun registerBlockEntity(blockEntity: BlockEntity): BlockEntityStateContainer {
        val key = getKey(blockEntity)
        val container = trackedEntities.computeIfAbsent(key) {
            BlockEntityStateContainer(blockEntity)
        }
        return container
    }

    /** Stops tracking [blockEntity] for every player. Check [hasTrackedPlayers] first. */
    fun unregisterBlockEntity(blockEntity: BlockEntity) {
        val key = getKey(blockEntity)
        trackedEntities.remove(key)?.reset()
        trackedPlayers.remove(key)
    }

    /** Starts sending [blockEntity]'s synced fields to [player], beginning with all of their current values. */
    fun addTrackedPlayer(blockEntity: BlockEntity, player: ServerPlayer) {
        val key = getKey(blockEntity)
        trackedPlayers.computeIfAbsent(key) { mutableSetOf() }.add(player)

        // Only changes are sent, so without this the player sees nothing until something changes.
        val container = registerBlockEntity(blockEntity)
        container.captureCurrentValues()
        container.markAllDirty()
    }

    /** Whether any player is watching [blockEntity]. */
    fun hasTrackedPlayers(blockEntity: BlockEntity): Boolean =
        trackedPlayers[getKey(blockEntity)]?.isNotEmpty() == true

    /** Stops sending [blockEntity]'s synced fields to [player]. */
    fun removeTrackedPlayer(blockEntity: BlockEntity, player: ServerPlayer) {
        val key = getKey(blockEntity)
        trackedPlayers[key]?.remove(player)
        if (trackedPlayers[key]?.isEmpty() == true) {
            trackedPlayers.remove(key)
        }
    }

    /** [blockEntity]'s container, or `null` if it isn't tracked. */
    fun getContainer(blockEntity: BlockEntity): BlockEntityStateContainer? {
        return trackedEntities[getKey(blockEntity)]
    }

    /**
     * Sends every change to the players watching.
     *
     * @param currentTick the current server tick
     * @param networkChannel sends a packet to some players
     */
    fun syncDirtyEntities(
        currentTick: Long,
        networkChannel: (BlockEntityStatePacket, List<ServerPlayer>) -> Unit = DEFAULT_NETWORK_SENDER,
    ) {
        trackedEntities.forEach { (key, container) ->
            val packet = container.generatePacket(currentTick) ?: return@forEach
            val players = trackedPlayers[key] ?: emptySet()
            if (players.isNotEmpty()) {
                networkChannel(packet, players.toList())
                container.clearDirty(currentTick)
            }
        }
    }

    /** Stops tracking everything. */
    fun clear() {
        trackedEntities.values.forEach { it.reset() }
        trackedEntities.clear()
        trackedPlayers.clear()
    }

    /** A key made of [blockEntity]'s dimension and position. */
    private fun getKey(blockEntity: BlockEntity): String {
        val levelName = blockEntity.level?.hashCode() ?: 0
        return "${levelName}_${blockEntity.blockPos.x}_${blockEntity.blockPos.y}_${blockEntity.blockPos.z}"
    }

    /** Sends packets through [ArchieNetworkChannel]. */
    private val DEFAULT_NETWORK_SENDER: (BlockEntityStatePacket, List<ServerPlayer>) -> Unit = { packet, players ->
        ArchieNetworkChannel.toPlayers(players, packet)
    }
}

/** This block entity's container, created if needed. */
fun BlockEntity.getStateContainer(): BlockEntityStateContainer =
    BlockEntityStateManager.getContainer(this) ?: BlockEntityStateManager.registerBlockEntity(this)
