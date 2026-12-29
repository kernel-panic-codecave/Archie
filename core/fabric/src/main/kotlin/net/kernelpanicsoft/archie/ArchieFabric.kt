package net.kernelpanicsoft.archie

import net.kernelpanicsoft.archie.client.ArchieFabricClient
import net.fabricmc.api.ClientModInitializer
import net.fabricmc.api.ModInitializer
import net.kernelpanicsoft.archie.gametest.platform.ThreadingImpl

/** Archie's entrypoint on Fabric. */
object ArchieFabric : ModInitializer, ClientModInitializer {
    override fun onInitialize()
    {
        Archie.init()
        Archie.initCommon()
    }

    override fun onInitializeClient()
    {
        ArchieFabricClient.register()
        Archie.initClient()
    }
}
