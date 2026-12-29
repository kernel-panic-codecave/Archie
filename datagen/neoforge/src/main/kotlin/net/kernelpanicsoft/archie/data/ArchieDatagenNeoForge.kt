package net.kernelpanicsoft.archie.data

import net.kernelpanicsoft.archie.Archie
import net.kernelpanicsoft.archie.data.internal.ArchieDatagen
import net.kernelpanicsoft.archie.data.platform.ADataGeneratorPlatform
import net.kernelpanicsoft.archie.events.datagen.ADatagenEvents
import net.neoforged.fml.common.Mod

/**
 * The entrypoint of `archie-datagen` on NeoForge. It also registers Archie itself, as `archie-core` doesn't depend on this
 * module.
 */
@Mod("archie_datagen")
object ArchieDatagenNeoForge
{
	init
	{
		if (ADataGeneratorPlatform.isDataGen)
		{
			ADatagenEvents += Archie.MOD
			ArchieDatagen.init()
		}
	}
}
