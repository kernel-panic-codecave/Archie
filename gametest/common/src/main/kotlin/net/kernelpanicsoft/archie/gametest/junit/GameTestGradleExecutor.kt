package net.kernelpanicsoft.archie.gametest.junit

import java.nio.channels.FileChannel
import java.nio.file.Path
import java.nio.file.StandardOpenOption
import java.time.Duration
import java.util.concurrent.CompletableFuture
import java.util.concurrent.CompletionException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.locks.ReentrantLock
import kotlin.io.path.appendText
import kotlin.io.path.createDirectories
import kotlin.io.path.exists
import kotlin.io.path.outputStream
import kotlin.io.path.readLines

/** One test's pass/fail outcome, parsed from a GameTest invocation's log output. */
internal data class TestResult(
	val testId: String,
	val passed: Boolean,
)

/** The outcome of one [GameTestGradleExecutor.start] invocation, including per-test results parsed from its log. */
internal data class GameTestGradleResult(
	val success: Boolean,
	val command: List<String>,
	val exitCode: Int,
	val logFile: Path,
	val logTail: String,
	val testResults: Map<String, TestResult> = emptyMap(), // testId -> TestResult
)

/**
 * A running Gradle process. `liveTestResults` has the results so far, read from its output, so that each test can be
 * reported right away.
 */
internal class GameTestGradleHandle(
	val invocation: GameTestGradleInvocation,
	private val liveTestResults: ConcurrentHashMap<String, TestResult>,
	val result: CompletableFuture<GameTestGradleResult>,
) {
	/**
	 * Waits until the test [testId] has a result, or the process ends.
	 *
	 * @return the result, or `null` if the process ended without one, for example after a crash
	 */
	fun awaitTestResult(testId: String, pollInterval: Duration = Duration.ofMillis(200)): TestResult? {
		while (!result.isDone) {
			liveTestResults[testId]?.let { return it }
			Thread.sleep(pollInterval.toMillis())
		}
		return liveTestResults[testId]
	}
}

/** Shells out to the Gradle wrapper to run one [GameTestGradleInvocation], capturing and parsing its log output. */
internal object GameTestGradleExecutor {
	/** Backs every in-flight invocation's blocking wait-for-exit; sized generously since these are I/O-bound, not CPU-bound. */
	private val ioExecutor = Executors.newCachedThreadPool { runnable ->
		Thread(runnable, "archie-gametest-runner").apply { isDaemon = true }
	}

	/**
	 * Set by the first run started, which builds everything once before the others may start.
	 *
	 * Each run is a Gradle process of its own, and they share build outputs. Building those at the same time would corrupt
	 * them. This only covers runs started from this process, see [withCrossProcessPrimingLock] for others.
	 */
	private val primingClaimed = AtomicBoolean(false)
	private val primingComplete = CompletableFuture<Void>()

	/** Starts a run and returns at once, so that several can go on at the same time. */
	fun start(
		invocation: GameTestGradleInvocation,
		timeout: Duration,
		workspaceRoot: Path,
	): GameTestGradleHandle {
		if (primingClaimed.compareAndSet(false, true)) {
			runCatching { primeSharedBuildOutputs(workspaceRoot) }
				.onSuccess { primingComplete.complete(null) }
				.onFailure { primingComplete.completeExceptionally(it) }
				.getOrThrow()
		} else {
			try {
				primingComplete.join()
			} catch (e: CompletionException) {
				throw IllegalStateException("Shared build output priming failed; see cause", e.cause ?: e)
			}
		}

		val liveTestResults = ConcurrentHashMap<String, TestResult>()
		val result = CompletableFuture.supplyAsync(
			{ withLoaderRunLock(workspaceRoot, invocation.loader) { runProcess(invocation, timeout, workspaceRoot, liveTestResults) } },
			ioExecutor,
		)

		return GameTestGradleHandle(invocation, liveTestResults, result)
	}

	/** Builds everything once, so that the runs find the shared build outputs ready. */
	private fun primeSharedBuildOutputs(workspaceRoot: Path) {
		withCrossProcessPrimingLock {
			val logsDir = workspaceRoot.resolve("build/tmp/junit-gametest-runner").createDirectories()
			val logFile = logsDir.resolve("priming.log")

			val wrapper = resolveGradleWrapper(workspaceRoot)
			val command = listOf(wrapper.toString(), "assemble", "--console=plain", "--no-daemon")

			val process = ProcessBuilder(command)
				.directory(workspaceRoot.toFile())
				.redirectErrorStream(true)
				.start()

			logFile.outputStream().bufferedWriter().use { writer ->
				process.inputStream.bufferedReader().useLines { lines ->
					lines.forEach { line ->
						println(line)
						writer.appendLine(line)
					}
				}
			}

			val exitCode = process.waitFor()
			check(exitCode == 0) {
				"Priming build ('${command.joinToString(" ")}') failed with exit code $exitCode. Log file: $logFile\n--- Log tail ---\n${tail(logFile)}"
			}
		}
	}

	/**
	 * Runs [action] while no other process does. The tests of `gametest` and `test` are in separate processes, and both build
	 * the same outputs. Uses a lock on a file in the system's temporary folder.
	 */
	private fun <T> withCrossProcessPrimingLock(action: () -> T): T {
		val lockFile = Path.of(System.getProperty("java.io.tmpdir"), "archie-gametest-priming.lock")
		FileChannel.open(lockFile, StandardOpenOption.CREATE, StandardOpenOption.WRITE).use { channel ->
			channel.lock().use {
				return action()
			}
		}
	}

	/** Per-(workspaceRoot, loader) in-JVM locks backing [withLoaderRunLock]. */
	private val loaderRunLocks = ConcurrentHashMap<Pair<Path, Loader>, ReentrantLock>()

	/**
	 * Runs [action] while no other run for the same loader does.
	 *
	 * The client and server runs of a loader share its build outputs. One could otherwise start Minecraft while the other is
	 * writing `fabric.mod.json`, and fail to read it. All runs of a [workspaceRoot] are started from this process, so the lock
	 * doesn't need a file. Java's file locks also throw an exception within one process, instead of waiting.
	 */
	private fun <T> withLoaderRunLock(workspaceRoot: Path, loader: Loader, action: () -> T): T {
		val lock = loaderRunLocks.computeIfAbsent(workspaceRoot to loader) { ReentrantLock() }
		lock.lock()
		try {
			return action()
		} finally {
			lock.unlock()
		}
	}

	private fun runProcess(
		invocation: GameTestGradleInvocation,
		timeout: Duration,
		workspaceRoot: Path,
		liveTestResults: ConcurrentHashMap<String, TestResult>,
	): GameTestGradleResult {
		val logsDir = workspaceRoot.resolve("build/tmp/junit-gametest-runner").createDirectories()
		val logFile = logsDir.resolve("${invocation.id.replace(':', '-')}.log")

		val wrapper = resolveGradleWrapper(workspaceRoot)
		val command = mutableListOf(wrapper.toString())
		command += invocation.taskPath
		command += "--console=plain"
		command += "--no-daemon"

		val extraArgs = System.getProperty("archie.junit.gametest.extraArgs")?.trim().orEmpty()
		if (extraArgs.isNotEmpty()) {
			command.addAll(extraArgs.split(Regex("\\s+")))
		}

		val process = ProcessBuilder(command)
			.directory(workspaceRoot.toFile())
			.redirectErrorStream(true)
			.start()

		val testPattern = when (invocation.side) {
			Side.SERVER -> Regex("""\[GameTest] (PASS|FAIL) (.+)""")
			Side.CLIENT -> Regex("""\[ClientGameTest] (PASS|FAIL) (.+)""")
		}

		val outputPump = Thread {
			logFile.outputStream().bufferedWriter().use { writer ->
				process.inputStream.bufferedReader().useLines { lines ->
					lines.forEach { line ->
						println(line)
						writer.appendLine(line)
						writer.flush()

						val match = testPattern.find(line)
						if (match != null) {
							val passed = match.groupValues[1] == "PASS"
							val testId = match.groupValues[2].trim()
							liveTestResults[testId] = TestResult(testId, passed)
						}
					}
				}
			}
		}.apply {
			name = "archie-gametest-output-${invocation.id}"
			isDaemon = true
			start()
		}

		return awaitCompletion(process, outputPump, timeout, logFile, command, liveTestResults)
	}

	private fun awaitCompletion(
		process: Process,
		outputPump: Thread,
		timeout: Duration,
		logFile: Path,
		command: List<String>,
		liveTestResults: Map<String, TestResult>,
	): GameTestGradleResult {
		val finished = process.waitFor(timeout.toMillis(), TimeUnit.MILLISECONDS)
		val exitCode = if (finished) process.exitValue() else {
			process.destroyForcibly()
			process.waitFor()
			-1
		}

		outputPump.join(5_000)

		if (!finished) {
			logFile.appendText("\n[runner] Timed out after ${timeout.toMinutes()} minute(s).\n")
		}

		val tail = tail(logFile)
		return GameTestGradleResult(
			success = finished && exitCode == 0,
			command = command,
			exitCode = exitCode,
			logFile = logFile,
			logTail = tail,
			testResults = liveTestResults.toMap(),
		)
	}

	private fun resolveGradleWrapper(workspaceRoot: Path): Path {
		val unix = workspaceRoot.resolve("gradlew")
		if (unix.exists()) return unix

		val windows = workspaceRoot.resolve("gradlew.bat")
		if (windows.exists()) return windows

		error("Could not locate Gradle wrapper in $workspaceRoot")
	}

	private fun tail(file: Path): String {
		if (!file.exists()) return "<missing log: $file>"
		val lines = file.readLines()
		return lines.takeLast(120).joinToString("\n")
	}
}
