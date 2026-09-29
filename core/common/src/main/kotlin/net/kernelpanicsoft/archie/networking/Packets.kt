package net.kernelpanicsoft.archie.networking

/**
 * A packet the server handles itself: registering its class with [NetworkChannel.serverbound]
 * wires [handleOnServer] up as its handler, with nothing else to write.
 */
interface ServerboundPacket {
	/** Handles this packet on the server, as sent by [IPacketContext.player]. */
	fun handleOnServer(context: IPacketContext)
}

/**
 * A packet the client handles itself: registering its class with [NetworkChannel.clientbound]
 * wires [handleOnClient] up as its handler, with nothing else to write.
 */
interface ClientboundPacket {
	/** Handles this packet on the client. */
	fun handleOnClient(context: IPacketContext)
}
