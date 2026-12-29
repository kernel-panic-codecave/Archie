package net.kernelpanicsoft.archie.gametest

import net.kernelpanicsoft.archie.gametest.internal.tests.ModelProbes
import net.kernelpanicsoft.archie.util.onClient
import net.fabricmc.api.ModInitializer
import net.kernelpanicsoft.archie.Archie
import net.kernelpanicsoft.archie.events.gametest.AGametestEvents
import net.kernelpanicsoft.archie.gametest.internal.ArchieGameTest
import net.kernelpanicsoft.archie.gametest.platform.AGameTestPlatform

/**
 * The entrypoint of `archie-gametest` on Fabric. It also registers Archie itself, as `archie-core` doesn't depend on this
 * module.
 */
object ArchieGameTestFabric : ModInitializer
{
	override fun onInitialize()
	{
		onClient { ModelProbes.registerLoader() }
		if (!AGameTestPlatform.isGameTest) return
		AGametestEvents += Archie.MOD
		ArchieGameTest.init()
		onClient { ModelProbes.register() }
	}
}
