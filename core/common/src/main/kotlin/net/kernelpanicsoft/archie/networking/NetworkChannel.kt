@file:OptIn(InternalSerializationApi::class)

package net.kernelpanicsoft.archie.networking

import dev.architectury.networking.NetworkManager
import dev.architectury.networking.transformers.PacketTransformer
import dev.architectury.networking.transformers.SplitPacketTransformer
import dev.architectury.utils.Env
import dev.architectury.utils.EnvExecutor
import dev.architectury.utils.GameInstance
import kotlinx.coroutines.Runnable
import kotlinx.serialization.*
import net.kernelpanicsoft.archie.serialization.SerializationManager
import net.kernelpanicsoft.archie.serialization.serializers.SResourceLocation
import net.kernelpanicsoft.archie.serialization.streamCodec
import net.minecraft.core.RegistryAccess
import net.minecraft.network.protocol.common.custom.CustomPacketPayload
import net.minecraft.resources.ResourceLocation
import net.minecraft.server.level.ServerChunkCache
import net.minecraft.server.level.ServerLevel
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.player.Player
import net.minecraft.world.level.ChunkPos
import kotlin.reflect.KClass

/** Handles a received packet of type [T]. */
typealias PacketHandler<T> = (T, IPacketContext) -> Unit

/**
 * The payload every packet of a channel is sent in: its number in the list of registered packets, and its
 * CBOR.
 */
@Serializable
internal data class Payload(
    val id: SResourceLocation,
    val index: Int,
    val data: ByteArray,
) : CustomPacketPayload {
    override fun type(): CustomPacketPayload.Type<out CustomPacketPayload?> =
        CustomPacketPayload.Type(id)

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (javaClass != other?.javaClass) return false
        other as Payload
        if (index != other.index) return false
        if (!data.contentEquals(other.data)) return false
        return true
    }

    override fun hashCode(): Int {
        var result = index
        result = 31 * result + data.contentHashCode()
        return result
    }
}

internal val PayloadCodec = Payload.serializer().streamCodec

/**
 * Sends packets between client and server. Packets are `@Serializable` data classes:
 * ```kotlin
 * @Serializable
 * data class CounterPacket(val value: Int)
 *
 * object MyNetwork : NetworkChannel(ResourceLocation.fromNamespaceAndPath("mymod", "main")) {
 *     fun init() {
 *         clientbound<CounterPacket> { packet, context -> println(packet.value) }
 *         register()
 *     }
 * }
 *
 * MyNetwork.toPlayer(player, CounterPacket(42))
 * ```
 * Register the same packets in the same order on both sides. Types that can't be `@Serializable` data
 * classes can be registered with an explicit [KSerializer].
 *
 * @param id the channel's id
 */
@Suppress("unused")
@OptIn(ExperimentalSerializationApi::class)
open class NetworkChannel(private val id: ResourceLocation) {
    private val clientPacketId = CustomPacketPayload.Type<Payload>(id.withSuffix("_client"))
    private val serverPacketId = CustomPacketPayload.Type<Payload>(id.withSuffix("_server"))

    private val serverClasses = mutableListOf<KClass<*>>()
    private val clientClasses = mutableListOf<KClass<*>>()

    private val serverSerializers = mutableListOf<KSerializer<Any>>()
    private val clientSerializers = mutableListOf<KSerializer<Any>>()

    private val serverboundHandlers = mutableListOf<(ByteArray, IPacketContext) -> Unit>()
    private val clientboundHandlers = mutableListOf<(ByteArray, IPacketContext) -> Unit>()

    /**
     * Registers a packet sent from client to server.
     *
     * @param klass the packet's class
     * @param handler runs on the server for each packet received
     * @throws IllegalArgumentException if [klass] isn't a `@Serializable` data class or is already registered
     */
    fun <T : Any> serverbound(klass: KClass<T>, handler: PacketHandler<T>) {
        require(klass.isData) { "Only data classes can be used as packets" }
        val serializer = klass.serializerOrNull()
            ?: throw IllegalArgumentException("Data class doesn't have a serializer. Did you forget to add @Serializable?")
        serverbound(klass, serializer, handler)
    }

    /**
     * Registers packets sent from client to server that handle themselves, see
     * [ServerboundPacket.handleOnServer].
     *
     * @throws IllegalArgumentException if one isn't a `@Serializable` data class or is already registered
     */
    @Suppress("UNCHECKED_CAST")
    fun serverbound(vararg packets: KClass<out ServerboundPacket>) {
        for (klass in packets) serverbound(klass as KClass<ServerboundPacket>) { packet, context -> packet.handleOnServer(context) }
    }

    /**
     * Registers a packet sent from client to server that handles itself, see
     * [ServerboundPacket.handleOnServer].
     *
     * @throws IllegalArgumentException if [T] isn't a `@Serializable` data class or is already registered
     */
    inline fun <reified T : ServerboundPacket> serverbound() = serverbound(T::class)

    /**
     * Registers a packet sent from client to server.
     *
     * @param handler runs on the server for each packet received
     * @throws IllegalArgumentException if [T] isn't a `@Serializable` data class or is already registered
     */
    inline fun <reified T : Any> serverbound(noinline handler: PacketHandler<T>) = serverbound(T::class, handler)

    /**
     * Registers a packet sent from client to server that has no serializer of its own.
     *
     * @param klass the packet's class
     * @param serializer reads and writes the packet
     * @param handler runs on the server for each packet received
     * @throws IllegalArgumentException if [klass] is already registered
     */
    @Suppress("UNCHECKED_CAST")
    fun <T : Any> serverbound(klass: KClass<T>, serializer: KSerializer<T>, handler: PacketHandler<T>) {
        require(serverClasses.find { it == klass } == null) { "Packet is already registered" }
        serverClasses.add(klass)
        serverSerializers.add(serializer as KSerializer<Any>)
        serverboundHandlers.add { bytes, ctx -> handler(SerializationManager.cbor.decodeFromByteArray(serializer, bytes), ctx) }
    }

    /**
     * Registers a packet sent from client to server that's only decoded when [handler] asks for it. Use it when
     * decoding has side effects and you need to check something first, such as the player's permissions.
     *
     * @param klass the packet's class
     * @param serializer reads and writes the packet
     * @param handler runs on the server for each packet received, with a function that decodes it
     * @throws IllegalArgumentException if [klass] is already registered
     */
    @Suppress("UNCHECKED_CAST")
    fun <T : Any> serverboundLazy(klass: KClass<T>, serializer: KSerializer<T>, handler: (decode: () -> T, IPacketContext) -> Unit) {
        require(serverClasses.find { it == klass } == null) { "Packet is already registered" }
        serverClasses.add(klass)
        serverSerializers.add(serializer as KSerializer<Any>)
        serverboundHandlers.add { bytes, ctx -> handler({ SerializationManager.cbor.decodeFromByteArray(serializer, bytes) }, ctx) }
    }

    /**
     * Registers a packet sent from server to client.
     *
     * @param klass the packet's class
     * @param handler runs on the client for each packet received
     * @throws IllegalArgumentException if [klass] isn't a `@Serializable` data class or is already registered
     */
    fun <T : Any> clientbound(klass: KClass<T>, handler: PacketHandler<T>) {
        require(klass.isData) { "Only data classes can be used as packets." }
        val serializer = klass.serializerOrNull()
            ?: throw IllegalArgumentException("Data class doesn't have a serializer. Did you forget to add @Serializable?")
        clientbound(klass, serializer, handler)
    }

    /**
     * Registers packets sent from server to client that handle themselves, see
     * [ClientboundPacket.handleOnClient].
     *
     * @throws IllegalArgumentException if one isn't a `@Serializable` data class or is already registered
     */
    @Suppress("UNCHECKED_CAST")
    fun clientbound(vararg packets: KClass<out ClientboundPacket>) {
        for (klass in packets) clientbound(klass as KClass<ClientboundPacket>) { packet, context -> packet.handleOnClient(context) }
    }

    /**
     * Registers a packet sent from server to client that handles itself, see
     * [ClientboundPacket.handleOnClient].
     *
     * @throws IllegalArgumentException if [T] isn't a `@Serializable` data class or is already registered
     */
    inline fun <reified T : ClientboundPacket> clientbound() = clientbound(T::class)

    /**
     * Registers a packet sent from server to client.
     *
     * @param handler runs on the client for each packet received
     * @throws IllegalArgumentException if [T] isn't a `@Serializable` data class or is already registered
     */
    inline fun <reified T : Any> clientbound(noinline handler: PacketHandler<T>) = clientbound(T::class, handler)

    /**
     * Registers a packet sent from server to client that has no serializer of its own.
     *
     * @param klass the packet's class
     * @param serializer reads and writes the packet
     * @param handler runs on the client for each packet received
     * @throws IllegalArgumentException if [klass] is already registered
     */
    @Suppress("UNCHECKED_CAST")
    fun <T : Any> clientbound(klass: KClass<T>, serializer: KSerializer<T>, handler: PacketHandler<T>) {
        require(clientClasses.find { it == klass } == null) { "Packet is already registered" }
        clientClasses.add(klass)
        clientSerializers.add(serializer as KSerializer<Any>)
        clientboundHandlers.add { bytes, ctx -> handler(SerializationManager.cbor.decodeFromByteArray(serializer, bytes), ctx) }
    }

    /**
     * Sends packets to the server.
     *
     * @throws IllegalArgumentException if [packets] is empty
     * @throws IllegalStateException if a packet isn't registered
     */
    fun <T : Any> toServer(vararg packets: T) {
        require(packets.isNotEmpty()) { "You need to specify one or more packets to send" }
        packets.map {
            createPayload(
                packet = it,
                classes = serverClasses,
                serializers = serverSerializers,
                payloadId = id.withSuffix("_client"),
                missingMessage = "Trying to send a packet to server but it hasn't registered the packet and its handler",
            )
        }.forEach { NetworkManager.sendToServer(it) }
    }

    /**
     * Sends packets to [player].
     *
     * @throws IllegalArgumentException if [packets] is empty
     */
    fun <T : Any> toPlayer(player: ServerPlayer, vararg packets: T) {
        require(packets.isNotEmpty()) { "You need to specify one or more packets to send" }
        createPayloads(packets).forEach { NetworkManager.sendToPlayer(player, it) }
    }

    /**
     * Sends packets to [players]. Does nothing if there are none.
     *
     * @throws IllegalArgumentException if [packets] is empty
     */
    fun <T : Any> toPlayers(players: List<ServerPlayer>, vararg packets: T) {
        require(packets.isNotEmpty()) { "You need to specify one or more packets to send" }
        if (players.isEmpty()) return
        createPayloads(packets).forEach { NetworkManager.sendToPlayers(players, it) }
    }

    /**
     * Sends packets to everyone on the server.
     *
     * @throws IllegalArgumentException if [packets] is empty
     * @throws IllegalStateException if there's no server running
     */
    fun <T : Any> toAllPlayers(vararg packets: T) {
        require(packets.isNotEmpty()) { "You need to specify one or more packets to send" }
        val server = GameInstance.getServer()
            ?: throw IllegalStateException("Cannot send clientbound payloads on the client")
        createPayloads(packets).forEach { NetworkManager.sendToPlayers(server.playerList.players, it) }
    }

    /**
     * Sends packets to everyone in [level].
     *
     * @throws IllegalArgumentException if [packets] is empty
     */
    fun <T : Any> toPlayersInDimension(level: ServerLevel, vararg packets: T) {
        require(packets.isNotEmpty()) { "You need to specify one or more packets to send" }
        createPayloads(packets).forEach { NetworkManager.sendToPlayers(level.players(), it) }
    }

    /**
     * Sends packets to everyone within [radius] blocks of a position in [level].
     *
     * @param exclude a player to leave out, or `null`
     * @throws IllegalArgumentException if [packets] is empty
     */
    fun <T : Any> toNearPlayers(
        level: ServerLevel,
        exclude: ServerPlayer? = null,
        x: Double,
        y: Double,
        z: Double,
        radius: Double,
        vararg packets: T,
    ) {
        require(packets.isNotEmpty()) { "You need to specify one or more packets to send" }
        val radiusSq = radius * radius
        val players = level.players().filter { it !== exclude && it.distanceToSqr(x, y, z) <= radiusSq }
        toPlayers(players, *packets)
    }

    /**
     * Sends packets to everyone who has [entity] loaded.
     *
     * @param self also sends them to [entity] if it's a player
     * @throws IllegalArgumentException if [packets] is empty
     * @throws IllegalStateException if called on the client
     */
    fun <T : Any> toPlayersTrackingEntity(entity: Entity, self: Boolean = false, vararg packets: T) {
        require(packets.isNotEmpty()) { "You need to specify one or more packets to send" }
        val chunk = entity.level().chunkSource as? ServerChunkCache
            ?: throw IllegalStateException("Cannot send clientbound payloads on the client")
        val access = entity.level().registryAccess()
        for (payload in createPayloads(packets)) {
            val packet = NetworkManager.toPacket(NetworkManager.Side.S2C, payload, access)
            if (self) chunk.broadcastAndSend(entity, packet) else chunk.broadcast(entity, packet)
        }
    }

    /** Sends packets to everyone who has the chunk at [pos] loaded. */
    fun <T : Any> toPlayersTrackingChunk(level: ServerLevel, pos: ChunkPos, vararg packets: T) =
        toPlayers(level.chunkSource.chunkMap.getPlayers(pos, false), *packets)

    private fun <T : Any> createPayloads(packets: Array<out T>): List<Payload> {
        return packets.map {
            createPayload(
                packet = it,
                classes = clientClasses,
                serializers = clientSerializers,
                payloadId = id.withSuffix("_server"),
                missingMessage = "Trying to send a packet to clients but client hasn't registered the packet and its handler",
            )
        }
    }

    private fun <T : Any> createPayload(
        packet: T,
        classes: List<KClass<*>>,
        serializers: List<KSerializer<Any>>,
        payloadId: ResourceLocation,
        missingMessage: String,
    ): Payload {
        val index = classes.indexOfFirst { it == packet::class }
        if (index < 0) throw IllegalStateException(missingMessage)
        val bytes = SerializationManager.cbor.encodeToByteArray(serializers[index], packet)
        return Payload(payloadId, index, bytes)
    }

    private fun decodeDispatchData(
        payload: Payload,
        handlers: List<(ByteArray, IPacketContext) -> Unit>,
        missingHandlerMessage: String,
        ctx: NetworkManager.PacketContext,
    ) {
        val handler = handlers.getOrNull(payload.index)
            ?: throw NoSuchElementException(missingHandlerMessage)
        handler(payload.data, object : IPacketContext {
            override val player: Player get() = ctx.player
            override val registryAccess: RegistryAccess get() = ctx.registryAccess()
        })
    }

    /**
     * Registers the channel. Call once when your mod starts, after registering its packets.
     *
     * Packets too large for Minecraft to send, over 32 KiB towards the server, are split and put back together.
     */
    fun register() {
        // Architectury keeps receivers in plain maps, and NeoForge starts several mods at the same time.
        synchronized(NetworkManager::class.java) {
            EnvExecutor.runInEnv(Env.SERVER) {
                Runnable {
                    NetworkManager.registerS2CPayloadType(serverPacketId, PayloadCodec, transformers())
                }
            }
            EnvExecutor.runInEnv(Env.CLIENT) {
                Runnable {
                    NetworkManager.registerReceiver(NetworkManager.Side.S2C, serverPacketId, PayloadCodec, transformers()) { payload, ctx ->
                        decodeDispatchData(
                            payload = payload,
                            handlers = clientboundHandlers,
                            missingHandlerMessage = "No handler was found on the clientside. Did you forget to do clientbound?",
                            ctx = ctx,
                        )
                    }
                }
            }

            NetworkManager.registerReceiver(NetworkManager.Side.C2S, clientPacketId, PayloadCodec, transformers()) { payload, ctx ->
                decodeDispatchData(
                    payload = payload,
                    handlers = serverboundHandlers,
                    missingHandlerMessage = "No handler was found on the serverside. Did you forget to do serverbound?",
                    ctx = ctx,
                )
            }
        }
    }

    /** Applied to every packet, see [register]. */
    private fun transformers(): List<PacketTransformer> = listOf(SplitPacketTransformer())
}
