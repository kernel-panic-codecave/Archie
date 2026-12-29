package net.kernelpanicsoft.archie.gametest

import net.kernelpanicsoft.archie.gametest.internal.tests.ModelProbes
import net.kernelpanicsoft.archie.util.onClient
import net.kernelpanicsoft.archie.Archie
import net.kernelpanicsoft.archie.events.gametest.AGametestEvents
import net.kernelpanicsoft.archie.gametest.internal.ArchieGameTest
import net.kernelpanicsoft.archie.gametest.platform.AGameTestPlatform
import net.neoforged.fml.common.Mod

/**
 * The entrypoint of `archie-gametest` on NeoForge. It also registers Archie itself, as `archie-core` doesn't depend on this
 * module.
 */
@Mod("archie_gametest")
object ArchieGameTestNeoForge
{
	init
	{
		onClient { ModelProbes.registerLoader() }
		if (AGameTestPlatform.isGameTest)
		{
			AGametestEvents += Archie.MOD
			ArchieGameTest.init()
			onClient { ModelProbes.register() }
		}
	}
}
