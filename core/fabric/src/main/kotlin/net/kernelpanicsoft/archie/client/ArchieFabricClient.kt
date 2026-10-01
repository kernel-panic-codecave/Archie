package net.kernelpanicsoft.archie.client

import net.fabricmc.fabric.api.client.rendering.v1.CoreShaderRegistrationCallback
import net.kernelpanicsoft.archie.client.model.FabricGeometry
import net.kernelpanicsoft.archie.client.shader.ArchieShaders

/**
 * Archie's client hooks on Fabric - kept out of [net.kernelpanicsoft.archie.ArchieFabric] because
 * the events they name exist only on the client.
 */
object ArchieFabricClient {
	/** Hooks what Archie's cross-loader client registries need into Fabric's client events. */
	fun register() {
		FabricGeometry.register()
		CoreShaderRegistrationCallback.EVENT.register { context ->
			for (shader in ArchieShaders.registered) context.register(shader.id, shader.format) { shader.instance = it }
		}
	}
}
