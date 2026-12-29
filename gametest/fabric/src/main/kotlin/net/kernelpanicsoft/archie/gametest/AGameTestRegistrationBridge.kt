package net.kernelpanicsoft.archie.gametest

import net.kernelpanicsoft.archie.Archie
import net.kernelpanicsoft.archie.events.gametest.AGametestEvents
import net.kernelpanicsoft.archie.gametest.platform.AGameTestModFilter
import net.kernelpanicsoft.archie.gametest.platform.AGameTestPlatform
import net.kernelpanicsoft.archie.gametest.platform.AGameTestPlatform.isGameTest
import net.kernelpanicsoft.archie.mixin.fabric.FabricGameTestModInitializerMixin
import net.minecraft.gametest.framework.GameTestRegistry
import net.minecraft.gametest.framework.GlobalTestReporter

/** Registers the game tests with Fabric. Called by `FabricGameTestHelperMixin` before the tests start. */
object AGameTestRegistrationBridge
{
	/**
	 * Fires [AGametestEvents.REGISTER_GAME_TEST] for each mod selected by [AGameTestModFilter], and registers the test classes.
	 * Does nothing unless this [isGameTest].
	 *
	 * A mod without tests for the current side gets [NoOpGameTest], because Minecraft's test server doesn't start without any.
	 *
	 * @throws UnsupportedOperationException if two mods register the same class
	 */
	@JvmStatic
	fun registerGameTests()
	{
		if (!isGameTest) return
		Archie.LOGGER.info("Registering GameTests")
		GlobalTestReporter.replaceWith(VerboseTestReporter)
		val mods = AGameTestModFilter.selectMods(AGametestEvents.MODS.ifEmpty { listOf(Archie.MOD) })
		for (mod in mods)
		{
			AGametestEvents.REGISTER_GAME_TEST.invoker()(mod)
			val classes = AGameTestPlatform.testClasses.getOrPut(mod, ::mutableSetOf)
			val toRegister = if (classes.isEmpty()) setOf(NoOpGameTest::class.java) else classes
			for (clazz in toRegister)
			{
				if (FabricGameTestModInitializerMixin.getGameTestIds().containsKey(clazz))
				{
					throw UnsupportedOperationException(
						"Test class (${clazz.canonicalName}) has already been registered with mod (${mod.modId})"
					)
				}

				FabricGameTestModInitializerMixin.getGameTestIds()[clazz] = mod.modId
				GameTestRegistry.register(clazz)

				FabricGameTestModInitializerMixin.getLogger().debug(
					"Registered test class {} for mod {}",
					clazz.canonicalName,
					mod.modId
				)
			}
		}
	}
}
