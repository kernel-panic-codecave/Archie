package net.kernelpanicsoft.archie.gametest.platform

import dev.architectury.platform.Mod
import dev.architectury.utils.Env

/** Logical side used while collecting/running GameTests. */
enum class AGameTestSide {
	SERVER,
	CLIENT,
}

internal fun AGameTestSide.toEnv(): Env = when (this) {
	AGameTestSide.SERVER -> Env.SERVER
	AGameTestSide.CLIENT -> Env.CLIENT
}

/** Each loader's side of the game tests. */
expect object AGameTestPlatform
{
	/** `true` when the current process is running under a GameTest task (`runGametest`/`runGametestClient`). */
	val isGameTest: Boolean

	/** Active logical side for this GameTest run (supports launcher/property overrides). */
	val side: AGameTestSide?

	/** Register a test class for [mod] when GameTest bootstrapping occurs. */
	fun register(clazz: Class<*>, mod: Mod)
}

/**
 * Decides which mods' tests are run.
 *
 * Without a filter it's every loaded mod's, including those of mods you depend on. Set the system property
 * [GAMETEST_MOD_ID_FILTER_PROPERTY] to a comma-separated list of mod ids to run only theirs.
 */
object AGameTestModFilter {
	private const val GAMETEST_MOD_ID_FILTER_PROPERTY = "archie.gametest.modid"

	/**
	 * The [mods] to run tests for: those in [GAMETEST_MOD_ID_FILTER_PROPERTY], or all of them if it isn't set.
	 *
	 * @throws IllegalStateException if the property is set and none of [mods] match
	 */
	fun selectMods(mods: Collection<Mod>): List<Mod> {
		val filter = System.getProperty(GAMETEST_MOD_ID_FILTER_PROPERTY)?.trim().orEmpty()
		if (filter.isEmpty()) return mods.toList()

		val requestedIds = filter.split(',')
			.map { it.trim() }
			.filter { it.isNotEmpty() }
			.toSet()

		check(requestedIds.isNotEmpty()) {
			"No valid mod IDs specified in gametest filter '$GAMETEST_MOD_ID_FILTER_PROPERTY'"
		}

		val selected = mods.filter { it.modId in requestedIds }
		check(selected.isNotEmpty()) {
			"No gametests found for requested mod IDs: ${requestedIds.joinToString(",")} (available: ${mods.joinToString(",") { it.modId }})"
		}
		return selected
	}
}
