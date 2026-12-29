package net.kernelpanicsoft.archie.registries

import dev.architectury.platform.Mod
import dev.architectury.platform.hooks.EventBusesHooks
import net.minecraft.core.Registry
import net.minecraft.resources.ResourceKey
import net.neoforged.bus.api.EventPriority
import net.neoforged.neoforge.registries.RegisterEvent

/**
 * Runs [block] once the registry's entries exist, which is when [mod]'s [RegisterEvent] for it fires.
 *
 * It can't wait for a later event, such as the one for menu screens: Architectury handles those with listeners of its own,
 * and one added by [block] would be too late. The lowest priority makes it run after the entries were added.
 */
actual fun waitForRegistry(mod: Mod, registryKey: ResourceKey<out Registry<*>>, block: () -> Unit)
{
	EventBusesHooks.whenAvailable(mod.modId) { bus ->
		bus.addListener(EventPriority.LOWEST, RegisterEvent::class.java) { event ->
			if (event.registryKey == registryKey) block()
		}
	}
}
