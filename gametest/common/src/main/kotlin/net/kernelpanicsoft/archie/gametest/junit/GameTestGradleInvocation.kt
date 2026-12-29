package net.kernelpanicsoft.archie.gametest.junit

/** A mod loader [GameTestRunner] can launch a GameTest Gradle task for. */
enum class Loader {
	FABRIC,
	NEOFORGE,
}

/** The GameTest side (matches [net.kernelpanicsoft.archie.gametest.platform.AGameTestSide]) to launch. */
enum class Side {
	SERVER,
	CLIENT,
}

/**
 * A game test run for one loader and side.
 *
 * Its Gradle task depends on how the project is laid out:
 * - With a [version], there's a project for each Minecraft version, as with Stonecutter:
 *   `:gametest:fabric:1.21.1:runGametest`. The [projectPrefix] is `"gametest"`.
 * - Without one, there's a project for each loader: `:mymod-fabric:runGametest`. The [projectPrefix] is `"mymod"`.
 */
data class GameTestGradleInvocation(
	val loader: Loader,
	val side: Side,
	val projectPrefix: String,
	val version: String? = null,
) {
	/** The fully-qualified Gradle task path that launches this invocation, e.g. `:gametest:fabric:1.21.1:runGametest` or `:boilerplate-fabric:runGametest`. */
	val taskPath: String
		get() {
			val loaderName = loader.name.lowercase()
			val project = if (version == null) ":$projectPrefix-$loaderName" else ":$projectPrefix:$loaderName:$version"
			return when (side) {
				Side.SERVER -> "$project:runGametest"
				Side.CLIENT -> "$project:runGametestClient"
			}
		}

	/** A short id for this invocation, e.g. `"fabric:server"`, used in test/container display names. */
	val id: String
		get() = "${loader.name.lowercase()}:${side.name.lowercase()}"

	companion object {
		/**
		 * Reads a list of runs, such as `"fabric:server,neoforge:client"`.
		 *
		 * @throws IllegalArgumentException if part of it isn't a loader and a side
		 */
		fun parseMatrix(value: String, projectPrefix: String, version: String? = null): List<GameTestGradleInvocation> {
			if (value.isBlank()) return emptyList()
			return value.split(',').map { token ->
				val parts = token.trim().split(':')
				require(parts.size == 2) {
					"Invalid matrix token '$token'. Expected format <loader>:<side>, e.g. fabric:server"
				}
				GameTestGradleInvocation(
					loader = Loader.valueOf(parts[0].trim().uppercase()),
					side = Side.valueOf(parts[1].trim().uppercase()),
					projectPrefix = projectPrefix,
					version = version,
				)
			}
		}
	}
}

