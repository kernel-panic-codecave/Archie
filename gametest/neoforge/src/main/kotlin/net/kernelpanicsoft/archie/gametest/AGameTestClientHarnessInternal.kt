package net.kernelpanicsoft.archie.gametest

import dev.architectury.platform.Mod
import net.kernelpanicsoft.archie.Archie
import net.kernelpanicsoft.archie.events.gametest.AGametestEvents
import net.kernelpanicsoft.archie.gametest.platform.AGameTestPlatform
import net.kernelpanicsoft.archie.gametest.platform.AGameTestSide
import net.kernelpanicsoft.archie.gametest.platform.ThreadingImpl
import net.minecraft.client.Minecraft
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.system.exitProcess

/**
 * Kicks off the client GameTest run once the client has finished loading past its title-screen
 * overlay, called from `MinecraftClientMixin.onTick` on every client tick.
 */
internal object AGameTestClientHarnessInternal {
    private val hasRun = AtomicBoolean(false)

    /**
     * Runs the client tests, if this is a client test run and they haven't been started yet.
     *
     * It always closes the game afterwards, with an exit code other than 0 if a test failed, there were none, or they
     * couldn't be run. An exception wouldn't do: [ThreadingImpl.runTestThread] stores it, and the game would stay open.
     */
    @JvmStatic
    fun runIfNeeded()
    {
        if (!AGameTestPlatform.isGameTest || AGameTestPlatform.side != AGameTestSide.CLIENT) return
        if (!hasRun.compareAndSet(false, true)) return

        ThreadingImpl.runTestThread {
            val passed = try {
                runTests()
            } catch (failure: Throwable) {
                Archie.LOGGER.error("Client GameTests could not be run", failure)
                false
            }
            if (!passed) exitProcess(1)
            Minecraft.getInstance().stop()
        }
    }

    /** Returns whether there were tests, and all of them passed. */
    private fun runTests(): Boolean
    {
        val mods = AGametestEvents.MODS.ifEmpty { listOf(Archie.MOD) }
        mods.forEach { mod -> AGametestEvents.REGISTER_GAME_TEST.invoker()(mod) }

        val collected: Map<Mod, List<Class<*>>> = AGameTestPlatform.testClasses.mapValues { it.value.toList() }
        val summary = AClientGameTestHarness.run(collected, AGameTestPlatform.side)
        if (summary.failed > 0) {
            val details = summary.failedDetails.joinToString("\n") { failure ->
                " - ${failure.testId}: ${failure.rootCause}"
            }
            Archie.LOGGER.error("Client GameTests failed: {} failing test(s)\n{}", summary.failed, details)
            return false
        }
        if (summary.passed + summary.failed + summary.skipped == 0) {
            Archie.LOGGER.error("No client GameTests found for {}", mods.joinToString { it.modId })
            return false
        }
        return true
    }
}
