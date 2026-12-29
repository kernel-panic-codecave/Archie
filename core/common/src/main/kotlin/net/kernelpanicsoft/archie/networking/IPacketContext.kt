package net.kernelpanicsoft.archie.networking

import net.minecraft.client.Minecraft
import net.minecraft.core.RegistryAccess
import net.minecraft.world.entity.player.Player

/** What a packet handler gets along with the packet. */
interface IPacketContext {
    /**
     * The player associated with the packet. On the server this is the sending [net.minecraft.server.level.ServerPlayer];
     * on the client this is the local player.
     */
    val player: Player

    /**
     * The [RegistryAccess] for the current connection, providing access to dynamic registries.
     */
    val registryAccess: RegistryAccess

    /** The client. Only use it in clientbound handlers, as it doesn't exist on a dedicated server. */
    val minecraft: Minecraft get() = Minecraft.getInstance()
}
