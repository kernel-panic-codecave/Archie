package net.kernelpanicsoft.archie.gametest

import net.kernelpanicsoft.archie.gametest.internal.EMPTY
import net.minecraft.gametest.framework.GameTest
import net.minecraft.gametest.framework.GameTestHelper

/**
 * A test that always passes. Registered for a mod without tests for the current side, because Minecraft's test server
 * doesn't start without any.
 */
@Suppress("unused")
class NoOpGameTest {
	@GameTest(template = EMPTY)
	fun GameTestHelper.testNoOpPlaceholder() {
		succeed()
	}
}
