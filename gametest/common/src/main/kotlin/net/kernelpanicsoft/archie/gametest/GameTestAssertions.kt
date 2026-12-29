package net.kernelpanicsoft.archie.gametest

import net.minecraft.gametest.framework.GameTestHelper

/**
 * Fails this GameTest via [GameTestHelper.fail] with [message] if [condition] is `false`.
 */
fun GameTestHelper.assertTrue(condition: Boolean, message: () -> String)
{
	if (!condition) {
		fail(message())
	}
}

/**
 * Fails the test unless both values are equal.
 *
 * @param message the message if it fails, by default with both values
 */
fun <T> GameTestHelper.assertEquals(
	expected: T,
	actual: T,
	message: () -> String = { "Expected <$expected>, got <$actual>" },
)
{
	if (expected != actual) {
		fail(message())
	}
}

/**
 * Fails the test unless [block] throws a [T].
 *
 * @return what it threw
 */
inline fun <reified T : Throwable> GameTestHelper.expectThrows(noinline block: () -> Unit): T
{
	return try {
		block()
		fail("Expected exception ${T::class.simpleName} to be thrown")
		throw IllegalStateException("Unreachable")
	} catch (t: Throwable) {
		if (t is T) t
		else {
			fail("Expected ${T::class.simpleName}, got ${t::class.simpleName}")
			throw IllegalStateException("Unreachable", t)
		}
	}
}
