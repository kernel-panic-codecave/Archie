package net.kernelpanicsoft.archie.gametest

import dev.architectury.platform.Mod
import net.kernelpanicsoft.archie.Archie
import net.kernelpanicsoft.archie.events.gametest.AGametestEvents
import net.kernelpanicsoft.archie.gametest.platform.AGameTestModFilter
import net.kernelpanicsoft.archie.gametest.platform.AGameTestPlatform
import net.neoforged.fml.ModList
import net.neoforged.neoforge.event.RegisterGameTestsEvent

/** Registers the game tests with NeoForge. */
object AGameTestRegistrationBridge
{
	/** The mod that registered each test class. `GameTestHooksMixin` uses it for templates without a namespace. */
	@JvmStatic
	@get:JvmName("getTestClassToMod")
	val testClassToMod: Map<Class<*>, Mod>
		get() = buildMap {
			AGameTestPlatform.testClasses.forEach { (mod, classes) ->
				classes.forEach { put(it, mod) }
			}
		}

	/**
	 * Fires [AGametestEvents.REGISTER_GAME_TEST] for each mod selected by [AGameTestModFilter] when NeoForge collects game
	 * tests, and registers the test classes. Does nothing unless this is a game test run.
	 *
	 * A mod without tests for the current side gets [NoOpGameTest], because Minecraft's test server doesn't start without any.
	 */
	@JvmStatic
	@JvmName("addEventHandlers")
	fun addEventHandlers()
	{
		if (!AGameTestPlatform.isGameTest) return

		for (mod in AGameTestModFilter.selectMods(AGametestEvents.MODS.ifEmpty { listOf(Archie.MOD) }))
		{
			ModList.get().getModContainerById(mod.modId).ifPresent {
				it.eventBus?.addListener<RegisterGameTestsEvent> { event ->
					AGametestEvents.REGISTER_GAME_TEST.invoker()(mod)
					val classes = AGameTestPlatform.testClasses.getOrPut(mod, ::mutableSetOf)
					for (clazz in if (classes.isEmpty()) setOf(NoOpGameTest::class.java) else classes)
					{
						event.register(clazz)
					}
				}
			}
		}
	}
}
