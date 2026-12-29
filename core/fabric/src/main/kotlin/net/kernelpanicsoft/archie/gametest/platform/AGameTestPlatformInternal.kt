package net.kernelpanicsoft.archie.gametest.platform

import dev.architectury.platform.Mod

/** The registered test classes. `AGameTestRegistrationBridge` in `archie-gametest` runs them. */
internal object AGameTestPlatformInternal
{
	/** Test classes registered via [AGameTestPlatform.register], keyed by owning mod. */
	@JvmField
	internal val testClasses: MutableMap<Mod, MutableSet<Class<*>>> = mutableMapOf()
}
