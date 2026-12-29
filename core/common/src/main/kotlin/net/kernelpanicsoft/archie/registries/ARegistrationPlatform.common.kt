package net.kernelpanicsoft.archie.registries

import dev.architectury.platform.Mod
import net.minecraft.core.Registry
import net.minecraft.resources.ResourceKey

/**
 * Runs [block] on the client as soon as the entries of a registry exist, in time to register screens and
 * renderers for them. Call it only on the client, e.g. inside [net.kernelpanicsoft.archie.util.onClient].
 *
 * On Fabric it runs at once. On NeoForge it waits for the registry's event. Architectury's
 * [LifecycleEvent.SETUP][dev.architectury.event.events.common.LifecycleEvent.SETUP] would be too late there:
 * screens registered from it are silently ignored.
 *
 * @param mod the mod registering the entries
 * @param registryKey the registry to wait for
 */
expect fun waitForRegistry(mod: Mod, registryKey: ResourceKey<out Registry<*>>, block: () -> Unit)
