package net.kernelpanicsoft.archie.data

import net.fabricmc.api.ModInitializer
import net.kernelpanicsoft.archie.Archie
import net.kernelpanicsoft.archie.data.internal.ArchieDatagen
import net.kernelpanicsoft.archie.data.platform.ADataGeneratorPlatform
import net.kernelpanicsoft.archie.events.datagen.ADatagenEvents

/**
 * The entrypoint of `archie-datagen` on Fabric. It also registers Archie itself, as `archie-core` doesn't depend on this
 * module.
 */
object ArchieDatagenFabric : ModInitializer
{
	override fun onInitialize()
	{
		if (!ADataGeneratorPlatform.isDataGen) return
		ADatagenEvents += Archie.MOD
		ArchieDatagen.init()
	}
}
