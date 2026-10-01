package net.kernelpanicsoft.archie.client

import net.kernelpanicsoft.archie.client.model.ModelBakeEvents
import net.kernelpanicsoft.archie.client.model.ModelLoaders
import net.kernelpanicsoft.archie.client.model.NeoForgeGeometry
import net.kernelpanicsoft.archie.client.shader.ArchieShaders
import net.minecraft.client.renderer.ShaderInstance
import net.neoforged.bus.api.IEventBus
import net.neoforged.neoforge.client.event.ModelEvent
import net.neoforged.neoforge.client.event.RegisterShadersEvent

/**
 * Archie's client hooks on NeoForge's mod bus - kept out of [net.kernelpanicsoft.archie.ArchieNeoForge]
 * because the events they name exist only on the client.
 */
object ArchieNeoForgeClient {
	/** Listens on [bus] for what Archie's cross-loader client registries need. */
	fun register(bus: IEventBus) {
		bus.addListener(ModelEvent.ModifyBakingResult::class.java) { event ->
			ModelBakeEvents.bake(event.models) { material -> event.textureGetter.apply(material) }
		}
		bus.addListener(ModelEvent.RegisterGeometryLoaders::class.java) { event ->
			for ((id, loader) in ModelLoaders.registered) event.register(id, NeoForgeGeometry.loaderFor(loader))
		}
		bus.addListener(RegisterShadersEvent::class.java) { event ->
			for (shader in ArchieShaders.registered) {
				event.registerShader(ShaderInstance(event.resourceProvider, shader.id, shader.format)) { shader.instance = it }
			}
		}
	}
}
