package net.kernelpanicsoft.archie.client

import net.fabricmc.fabric.api.client.rendering.v1.CoreShaderRegistrationCallback
import net.kernelpanicsoft.archie.client.model.FabricGeometry
import net.kernelpanicsoft.archie.client.shader.ArchieShaders

/**
 * Archie's client setup on Fabric. Separate from [net.kernelpanicsoft.archie.ArchieFabric], because the classes it uses
 * don't exist on a server.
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
