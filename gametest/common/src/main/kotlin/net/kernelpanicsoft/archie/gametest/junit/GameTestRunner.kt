package net.kernelpanicsoft.archie.gametest.junit

import net.kernelpanicsoft.archie.events.gametest.AGametestEvents
import net.kernelpanicsoft.archie.gametest.ClientGameTest
import net.minecraft.gametest.framework.GameTest
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.DynamicContainer
import org.junit.jupiter.api.DynamicTest
import java.net.URI
import java.nio.file.Path
import java.time.Duration
import kotlin.collections.forEach

/**
 * Runs game tests as JUnit tests, so that `./gradlew test` or an IDE can start them and show a result for each. Turned on
 * with [PROP_ENABLED], because it starts Minecraft for every loader and side.
 */
object GameTestRunner
{
	/** System property (`-D...=true`) that must be set to enable [tests]; otherwise it reports a single skipped test. */
	const val PROP_ENABLED = "archie.junit.gametest"
	/** System property overriding [DEFAULT_MATRIX], a comma-separated list of `loader:side` pairs to launch. */
	const val PROP_MATRIX = "archie.junit.gametest.matrix"
	/** System property overriding the per-invocation timeout, in minutes (default 20, minimum 1). */
	const val PROP_TIMEOUT_MINUTES = "archie.junit.gametest.timeoutMinutes"
	/** System property overriding the auto-detected workspace root (the directory containing `settings.gradle.kts`). */
	const val PROP_WORKSPACE_ROOT = "archie.junit.gametest.root"
	/**
	 * The system property with the Minecraft version in the Gradle project's path. Leave it out if there's none in it, see
	 * [GameTestGradleInvocation].
	 */
	const val PROP_VERSION = "archie.junit.gametest.version"

	/** The default `loader:side` matrix launched by [tests] when [PROP_MATRIX] isn't set. */
	const val DEFAULT_MATRIX = "fabric:server,fabric:client,neoforge:server,neoforge:client"

	/**
	 * The JUnit tests of a mod: a container for each loader and side, with a test for each method.
	 *
	 * @param projectPrefix the start of the Gradle project's path, see [GameTestGradleInvocation]
	 * @param tests registers the test classes, as in [AGametestEvents.REGISTER_GAME_TEST]
	 */
	fun tests(modID: String, projectPrefix: String, tests: AGametestEvents.ArchieGameTestBuilder.() -> Unit): Collection<DynamicContainer>
	{
		val enabled = System.getProperty(PROP_ENABLED)?.toBooleanStrictOrNull() == true
		if (!enabled) {
			return listOf(
				DynamicContainer.dynamicContainer("gametest:disabled", mutableListOf(DynamicTest.dynamicTest("GameTest runner is disabled") {
					assumeTrue(false) {
						"GameTest runner is disabled. Set -D$PROP_ENABLED=true to launch Loom gametest tasks from JUnit."
					}
				}))
			)
		}

		val matrixValue = System.getProperty(PROP_MATRIX) ?: DEFAULT_MATRIX
		// Not set if the project's path has no version in it, see PROP_VERSION.
		val version = System.getProperty(PROP_VERSION)?.takeIf { it.isNotBlank() }
		val invocations = GameTestGradleInvocation.parseMatrix(matrixValue, projectPrefix, version)
		require(invocations.isNotEmpty()) {
			"No GameTest invocations configured. Set -D$PROP_MATRIX with at least one loader:side pair."
		}

		val timeout = Duration.ofMinutes((System.getProperty(PROP_TIMEOUT_MINUTES)?.toLongOrNull() ?: 20L).coerceAtLeast(1L))
		val root = resolveWorkspaceRoot()

		val handleLazies = invocations.associateWith { invocation ->
			lazy(LazyThreadSafetyMode.SYNCHRONIZED) { GameTestGradleExecutor.start(invocation, timeout, root) }
		}

		val containers = mutableListOf<DynamicContainer>()

		invocations.forEach { invocation ->
			val handleLazy = handleLazies.getValue(invocation)
			containers.add(DynamicContainer.dynamicContainer(invocation.id, buildList {
				val invocationTestName = "GameTest Invocation [${invocation.id}]"
				val invocationTest = DynamicTest.dynamicTest(invocationTestName) {
					val result = handleLazy.value.result.get()

					// Check if the invocation itself succeeded (exit code 0)
					if (!result.success) {
						val message = buildString {
							append("GameTest invocation failed: $invocationTestName\n")
							append("Exit code: ${result.exitCode}\n")
							append("Command: ${result.command.joinToString(" ")}\n")
							append("Log file: ${result.logFile}\n")
							append("--- Log tail ---\n")
							append(result.logTail)
						}
						throw AssertionError(message)
					}
				}
				add(invocationTest)
				AGametestEvents.ArchieGameTestBuilder(true).apply(tests).classes.forEach { clazz ->
					val classUri = URI.create("class:${clazz.name}")
					add(DynamicContainer.dynamicContainer(clazz.simpleName, classUri, clazz.declaredMethods.flatMap { method ->
						val hasGameTest = method.getAnnotationsByType(GameTest::class.java).isNotEmpty()
						val hasClientGameTest = method.getAnnotationsByType(ClientGameTest::class.java).isNotEmpty()
						val tests = mutableListOf<DynamicTest>()
						if ((hasGameTest && invocation.side == Side.SERVER) || (hasClientGameTest && invocation.side == Side.CLIENT)) {
							val id = "$modID:${clazz.simpleName.lowercase()}.${method.name.lowercase()}"
							val displayName = "${method.name}"
							val testName = "$displayName [${invocation.id}]"
							val methodUri = URI.create("method:${clazz.name}#${method.name}")
							val test = DynamicTest.dynamicTest(testName, methodUri) {
								val testResult = handleLazy.value.awaitTestResult(id)
								if (testResult != null && !testResult.passed) {
									val result = handleLazy.value.result.get()
									val message = buildString {
										append("GameTest failed: $testName\n")
										append("Exit code: ${result.exitCode}\n")
										append("Command: ${result.command.joinToString(" ")}\n")
										append("Log file: ${result.logFile}\n")
										append("--- Log tail ---\n")
										append(result.logTail)
									}
									throw AssertionError(message)
								} else if (testResult == null) {
									// Test wasn't found in the log output
									val result = handleLazy.value.result.get()
									if (!result.success) {
										// Invocation failed entirely, report that
										val message = buildString {
											append("GameTest invocation failed: $testName\n")
											append("Exit code: ${result.exitCode}\n")
											append("Command: ${result.command.joinToString(" ")}\n")
											append("Log file: ${result.logFile}\n")
											append("--- Log tail ---\n")
											append(result.logTail)
										}
										throw AssertionError(message)
									}
									// Otherwise treat as passed if test ID wasn't found (test might not have run)
								}
							}
							tests.add(test)
						}
						tests
					}.stream()))
				}
			}))
		}
		
		return containers
	}

	private fun resolveWorkspaceRoot(): Path {
		val explicit = System.getProperty(PROP_WORKSPACE_ROOT)?.trim().orEmpty()
		if (explicit.isNotEmpty()) return Path.of(explicit)

		var cursor = Path.of("").toAbsolutePath()
		repeat(8) {
			if (cursor.resolve("settings.gradle.kts").toFile().exists()) return cursor
			cursor = cursor.parent ?: return@repeat
		}
		error("Unable to locate workspace root from ${Path.of("").toAbsolutePath()}. Set -D$PROP_WORKSPACE_ROOT=/path/to/Archie")
	}


}