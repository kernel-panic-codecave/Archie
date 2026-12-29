package net.kernelpanicsoft.archie.util

import dev.architectury.platform.Platform
import dev.architectury.utils.Env
import dev.architectury.utils.EnvExecutor
import dev.architectury.utils.GameInstance
import net.minecraft.client.Minecraft
import net.minecraft.server.MinecraftServer
import java.util.Optional
import java.util.function.Supplier

/**
 * Runs [client] on the client and [server] on a dedicated server, and returns the result. Client classes can
 * be used in [client], as it isn't loaded on a dedicated server.
 */
inline fun <T> foldEnv(crossinline client: () -> T, crossinline server: () -> T): T = EnvExecutor.getEnvSpecific<T>({ Supplier {
	client()
}}, { Supplier {
	server()
}})

/**
 * Runs [client] and returns its result, only on the physical client; returns [Optional.empty]
 * on a dedicated server without ever class-loading [client].
 */
inline fun <T> onClient(crossinline client: () -> T): Optional<T> = EnvExecutor.getInEnv<T>(Env.CLIENT) { Supplier { client() } }

/**
 * Runs [server] and returns its result, only on a dedicated server; returns [Optional.empty]
 * on the physical client without ever class-loading [server].
 */
inline fun <T> onServer(crossinline server: () -> T): Optional<T> = EnvExecutor.getInEnv<T>(Env.SERVER) { Supplier { server() } }

inline val isClient: Boolean get() = Platform.getEnvironment() == Env.CLIENT
inline val isServer: Boolean get() = Platform.getEnvironment() == Env.SERVER

/**
 * The client, or `null` on a dedicated server and while generating data.
 *
 * Use [requireMinecraftClient] in code that only runs while the game is open, and [withMinecraftClient]
 * otherwise.
 */
inline val minecraftClient: Minecraft? get() = GameInstance.getClient()

/**
 * The client, for code that can't run without one, such as a widget.
 *
 * @throws IllegalArgumentException if there is none
 */
inline val requireMinecraftClient: Minecraft
	get() = requireNotNull(GameInstance.getClient()) {
		"No Minecraft instance - this is a dedicated server or a data run. Use withMinecraftClient for work that may run without a client."
	}

/** Whether there is a client, see [withMinecraftClient]. */
inline val hasMinecraftClient: Boolean get() = GameInstance.getClient() != null

/**
 * Runs [block] if there is a client.
 *
 * [onClient] isn't enough for this, because it also runs while data is generated. Mods are loaded then, but
 * the game itself isn't started, so there's no [Minecraft].
 */
inline fun withMinecraftClient(crossinline block: Minecraft.() -> Unit) {
	onClient { GameInstance.getClient()?.block() }
}

inline val minecraftServer: MinecraftServer? get() = GameInstance.getServer()

/**
 * The server, for code that can't run without one, such as a block entity's tick. Use [minecraftServer] if
 * there may not be one.
 *
 * @throws IllegalArgumentException if there is none
 */
inline val requireMinecraftServer: MinecraftServer
	get() = requireNotNull(GameInstance.getServer()) {
		"No MinecraftServer - no world is running. Use minecraftServer where its absence is a legitimate answer."
	}

/** Whether a server is running, including the one in a singleplayer world. See [withMinecraftServer]. */
inline val hasMinecraftServer: Boolean get() = GameInstance.getServer() != null

/**
 * Runs [block] if a server is running, including the one in a singleplayer world. [onServer] would leave that
 * one out.
 */
inline fun withMinecraftServer(crossinline block: MinecraftServer.() -> Unit) {
	GameInstance.getServer()?.block()
}