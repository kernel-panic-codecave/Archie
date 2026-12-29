package net.kernelpanicsoft.archie.gametest.platform

import java.nio.file.Path
import java.util.Properties

/** Cross-loader bridge for dedicated server bootstrap used by client GameTests. */
expect object ADedicatedServerPlatform {
    /**
     * Starts a dedicated server and waits until it's ready.
     *
     * @param serverDirectory the folder to run it in
     * @param serverProperties its `server.properties`
     * @param timeoutSeconds how long to wait
     * @return the server, for the other functions here
     */
    fun start(serverDirectory: Path, serverProperties: Properties, timeoutSeconds: Long): Any

    /** Stops a server started with [start]. */
    fun stop(serverInstance: Any)

    /** The port the dedicated server identified by [serverInstance] is listening on. */
    fun port(serverInstance: Any): Int

    /** Whether the dedicated server identified by [serverInstance] is still running. */
    fun isAlive(serverInstance: Any): Boolean
}

