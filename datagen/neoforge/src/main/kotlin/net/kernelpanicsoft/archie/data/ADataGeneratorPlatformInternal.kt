package net.kernelpanicsoft.archie.data

import net.kernelpanicsoft.archie.data.platform.ADataGeneratorPlatform

import net.kernelpanicsoft.archie.events.datagen.ADatagenEvents
import net.neoforged.fml.ModList
import net.neoforged.neoforge.data.event.GatherDataEvent

/** Backs [ADataGeneratorPlatform] on NeoForge: wires each registered mod's [GatherDataEvent] listener into [ADatagenEvents.GATHER_DATA]. */
internal object ADataGeneratorPlatformInternal
{
	/**
	 * Makes [ADatagenEvents.GATHER_DATA] fire for each mod in [ADatagenEvents.MODS] when NeoForge generates data. Called by
	 * `DatagenModLoaderMixin`. Does nothing unless data is being generated.
	 */
	@JvmStatic
	@JvmName("addEventHandlers")
	fun addEventHandlers()
	{
		if (!ADataGeneratorPlatform.isDataGen) return

		for (mod in ADatagenEvents.MODS)
		{
			ModList.get().getModContainerById(mod.modId).ifPresent {
				it.eventBus?.addListener<GatherDataEvent> { event ->
					ADatagenEvents.GATHER_DATA.invoker()(ADataGeneratorNeoForge(event, mod))
				}
			}
		}
	}
}
