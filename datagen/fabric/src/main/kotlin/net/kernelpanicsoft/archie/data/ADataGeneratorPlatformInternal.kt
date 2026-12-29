package net.kernelpanicsoft.archie.data

import com.llamalad7.mixinextras.sugar.ref.LocalRef
import net.fabricmc.fabric.api.datagen.v1.DataGeneratorEntrypoint
import net.fabricmc.fabric.api.datagen.v1.FabricDataGenerator
import net.fabricmc.loader.api.FabricLoader
import net.fabricmc.loader.api.ModContainer
import net.fabricmc.loader.api.entrypoint.EntrypointContainer
import net.kernelpanicsoft.archie.data.platform.ADataGeneratorPlatform.isDataGen
import net.kernelpanicsoft.archie.events.datagen.ADatagenEvents
import net.minecraft.core.RegistrySetBuilder

/**
 * Gives Fabric's data generator an entrypoint for each mod in [ADatagenEvents.MODS], so that they don't need a
 * `fabric-datagen` one in their `fabric.mod.json`. Called by `FabricDataGenHelperMixin`.
 */
internal object ADataGeneratorPlatformInternal
{
	/**
	 * Adds an entrypoint for each mod in [ADatagenEvents.MODS], which fires [ADatagenEvents.GATHER_DATA]. Does nothing unless
	 * data is being generated.
	 */
	@JvmStatic
	@JvmName("addEntrypoints")
	internal fun addEntrypoints(dataGeneratorInitializers: LocalRef<MutableList<EntrypointContainer<DataGeneratorEntrypoint>>>)
	{
		if (!isDataGen) return

		// Fabric expects datagen entrypoints; inject one per registered Archie mod.
		val result = dataGeneratorInitializers.get().toMutableList()
		for (mod in ADatagenEvents.MODS)
		{
			result.add(object : EntrypointContainer<DataGeneratorEntrypoint>
			{
				override fun getEntrypoint(): DataGeneratorEntrypoint
				{
					return object : DataGeneratorEntrypoint
					{
						override fun onInitializeDataGenerator(fabricDataGenerator: FabricDataGenerator)
						{
							ADatagenEvents.GATHER_DATA.invoker()(ADataGeneratorFabric(fabricDataGenerator, mod))
						}

						override fun buildRegistry(registryBuilder: RegistrySetBuilder?)
						{
							super.buildRegistry(registryBuilder)
						}
					}
				}

				override fun getProvider(): ModContainer
				{
					return FabricLoader.getInstance().getModContainer(mod.modId).orElse(null)
				}
			})
		}
		dataGeneratorInitializers.set(result)
	}
}
