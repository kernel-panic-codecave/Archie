package net.kernelpanicsoft.archie.gametest.internal.tests

import earth.terrarium.common_storage_lib.resources.fluid.FluidResource
import net.kernelpanicsoft.archie.gametest.assertEquals
import net.kernelpanicsoft.archie.gametest.assertTrue
import net.kernelpanicsoft.archie.gametest.internal.EMPTY
import net.kernelpanicsoft.archie.transfer.ArchieFluidStorage
import net.minecraft.gametest.framework.GameTest
import net.minecraft.gametest.framework.GameTestHelper
import net.minecraft.world.level.material.Fluids

/**
 * Tests [ArchieFluidStorage] and [net.kernelpanicsoft.archie.transfer.ArchieFluidSlot].
 *
 * `FluidResource` has no `equals`, so `==` is only true for the same object. The tests create a new one each time, to check
 * that slots compare the fluids themselves.
 */
@Suppress("unused")
class ArchieFluidHandlerTests
{
	/** A new one each time, see [ArchieFluidHandlerTests]. */
	private fun water() = FluidResource.of(Fluids.WATER)

	private fun lava() = FluidResource.of(Fluids.LAVA)

	@GameTest(template = EMPTY)
	fun GameTestHelper.testTopUpAcceptsAnEqualButDistinctResource()
	{
		val storage = ArchieFluidStorage(BUCKET * 4, 1)

		assertEquals(BUCKET, storage.insert(water(), BUCKET, false))
		// Fails if the slot compares the resources with ==.
		assertEquals(BUCKET, storage.insert(water(), BUCKET, false))
		assertEquals(BUCKET * 2, storage.getAmount(0))
		succeed()
	}

	@GameTest(template = EMPTY)
	fun GameTestHelper.testExtractAcceptsAnEqualButDistinctResource()
	{
		val storage = ArchieFluidStorage(BUCKET * 4, 1)
		storage.insert(water(), BUCKET * 2, false)

		assertEquals(BUCKET * 2, storage.extract(water(), BUCKET * 2, false))
		assertTrue(storage.getResource(0).isBlank) {
			"Expected the slot to clear once fully drained, got ${storage.getResource(0)}"
		}
		succeed()
	}

	@GameTest(template = EMPTY)
	fun GameTestHelper.testInsertRespectsCapacity()
	{
		val storage = ArchieFluidStorage(BUCKET, 1)

		assertEquals(BUCKET, storage.insert(water(), BUCKET * 3, false))
		assertEquals(BUCKET, storage.getAmount(0))
		succeed()
	}

	/** Matching by value must not go so far as matching a *different* fluid. */
	@GameTest(template = EMPTY)
	fun GameTestHelper.testADifferentFluidIsStillRejected()
	{
		val storage = ArchieFluidStorage(BUCKET * 4, 1)
		storage.insert(water(), BUCKET, false)

		assertEquals(0L, storage.insert(lava(), BUCKET, false))
		assertEquals(0L, storage.extract(lava(), BUCKET, false))
		assertEquals(BUCKET, storage.getAmount(0))
		succeed()
	}

	@GameTest(template = EMPTY)
	fun GameTestHelper.testSimulatedCallsDoNotMutateStorage()
	{
		val storage = ArchieFluidStorage(BUCKET * 4, 1)
		storage.insert(water(), BUCKET, false)

		storage.insert(water(), BUCKET, true)
		storage.extract(water(), BUCKET, true)

		assertEquals(BUCKET, storage.getAmount(0))
		succeed()
	}

	private companion object
	{
		/** A bucket. Not `FluidAmounts.BUCKET`, which is 0 in Common Storage Lib 0.0.5. */
		const val BUCKET = 81_000L
	}
}
