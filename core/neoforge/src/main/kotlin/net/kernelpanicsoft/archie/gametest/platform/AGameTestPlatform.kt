package net.kernelpanicsoft.archie.gametest.platform

import dev.architectury.platform.Mod
import dev.architectury.platform.Platform

/** NeoForge implementation of [AGameTestPlatform]. */
@Suppress("unused")
actual object AGameTestPlatform
{
	private const val SIDE_OVERRIDE_PROP = "archie.gametest.side"
	private const val GAMETEST_PROP = "archie.gametest"

	/**
	 * Whether this is a game test run.
	 *
	 * Uses a property of Archie's own. Loom can pass those of the test run to the normal client as well, so NeoForge's can't
	 * be relied on.
	 */
	actual val isGameTest: Boolean
		get() = System.getProperty(GAMETEST_PROP)?.toBoolean() == true

	actual val side: AGameTestSide?
		get() {
			val override = System.getProperty(SIDE_OVERRIDE_PROP)?.trim()?.lowercase()
			return when (override) {
				"client" -> AGameTestSide.CLIENT
				"server" -> AGameTestSide.SERVER
				else -> null
			}
		}

	val testClasses: MutableMap<Mod, MutableSet<Class<*>>>
		get() = AGameTestPlatformInternal.testClasses

	actual fun register(clazz: Class<*>, mod: Mod)
	{
		testClasses.getOrPut(mod, ::mutableSetOf).add(clazz)
	}
}
