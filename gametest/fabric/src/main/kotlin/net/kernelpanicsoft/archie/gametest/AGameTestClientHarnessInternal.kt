package net.kernelpanicsoft.archie.gametest

import dev.architectury.platform.Mod
import net.kernelpanicsoft.archie.Archie
import net.kernelpanicsoft.archie.events.gametest.AGametestEvents
import net.kernelpanicsoft.archie.gametest.platform.AGameTestPlatform
import net.kernelpanicsoft.archie.gametest.platform.AGameTestSide
import net.kernelpanicsoft.archie.gametest.platform.ThreadingImpl
import net.minecraft.client.Minecraft
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Kicks off the client GameTest run once the client has finished loading past its title-screen
 * overlay, called from `MinecraftClientMixin.onTick` on every client tick.
 */
internal object AGameTestClientHarnessInternal {
    private val hasRun = AtomicBoolean(false)

    /**
     * Runs the client tests, if this is a client test run and they haven't been started yet.
     *
     * It always closes the game afterwards, with an exit code other than 0 if a test failed. An exception wouldn't do:
     * [ThreadingImpl.runTestThread] stores it, and the game would stay open.
     */
    @JvmStatic
    fun runIfNeeded()
    {
        if (!AGameTestPlatform.isGameTest || AGameTestPlatform.side != AGameTestSide.CLIENT) return
        if (!hasRun.compareAndSet(false, true)) return

        ThreadingImpl.runTestThread {
            val mods = AGametestEvents.MODS.ifEmpty { listOf(Archie.MOD) }
            mods.forEach { mod -> AGametestEvents.REGISTER_GAME_TEST.invoker()(mod) }

            val collected: Map<Mod, List<Class<*>>> = AGameTestPlatform.testClasses.mapValues { it.value.toList() }
            val summary = AClientGameTestHarness.run(collected, AGameTestPlatform.side)
            if (summary.failed > 0) {
                val details = summary.failedDetails.joinToString("\n") { failure ->
                    " - ${failure.testId}: ${failure.rootCause}"
                }
                Archie.LOGGER.error("Client GameTests failed: {} failing test(s)\n{}", summary.failed, details)
                kotlin.system.exitProcess(1)
            }
            Minecraft.getInstance().stop()
        }
    }
}
