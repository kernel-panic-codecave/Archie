package net.kernelpanicsoft.archie.test.gametest

import net.kernelpanicsoft.archie.gametest.internal.EMPTY
import net.minecraft.core.BlockPos
import net.minecraft.gametest.framework.GameTest
import net.minecraft.gametest.framework.GameTestHelper
import net.minecraft.world.entity.EntityType
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
import net.minecraft.world.level.block.Blocks
import net.minecraft.world.level.block.entity.ChestBlockEntity

/**
 * Tests [net.kernelpanicsoft.archie.serialization.ArchieDataAttachment] with the attachments in
 * [DataAttachmentTestFixtures], on Minecraft's own entities, block entities and items.
 */
@Suppress("unused")
class DataAttachmentTests
{
	@GameTest(template = EMPTY)
	fun GameTestHelper.testGetReturnsDefaultBeforeSet()
	{
		val pig = spawnWithNoFreeWill(EntityType.PIG, BlockPos(1, 2, 1))

		// Check this before reading the value: on Fabric, reading it stores the default, and has() is then true.
		if (DataAttachmentTestFixtures.counter.has(pig)) fail("Expected a freshly-spawned entity to have no explicitly-set value")
		if (DataAttachmentTestFixtures.counter.get(pig) != 0) fail("Expected a freshly-spawned entity to read back the default value")
		succeed()
	}

	@GameTest(template = EMPTY)
	fun GameTestHelper.testSetGetHasRemoveRoundTrip()
	{
		val pig = spawnWithNoFreeWill(EntityType.PIG, BlockPos(2, 2, 1))
		val attachment = DataAttachmentTestFixtures.counter

		attachment.set(pig, 5)
		if (attachment.get(pig) != 5) fail("Expected get() to return the value just set()")
		if (!attachment.has(pig)) fail("Expected has() to be true after set()")

		attachment.remove(pig)
		// Check has() immediately after remove(), before the get() below re-triggers the same
		// auto-persist-on-read behavior described above.
		if (attachment.has(pig)) fail("Expected has() to be false immediately after remove()")
		if (attachment.get(pig) != 0) fail("Expected get() to revert to the default after remove()")
		succeed()
	}

	@GameTest(template = EMPTY)
	fun GameTestHelper.testAttachmentOfMinecraftType()
	{
		val pig = spawnWithNoFreeWill(EntityType.PIG, BlockPos(2, 2, 2))
		DataAttachmentTestFixtures.home.set(pig, BlockPos(1, 2, 3))
		if (DataAttachmentTestFixtures.home.get(pig) != BlockPos(1, 2, 3)) fail("Expected get() to return the position just set()")
		succeed()
	}

	@GameTest(template = EMPTY)
	fun GameTestHelper.testModifyAppliesFunctionAndPersists()
	{
		val pig = spawnWithNoFreeWill(EntityType.PIG, BlockPos(3, 2, 1))
		val attachment = DataAttachmentTestFixtures.counter

		attachment.set(pig, 5)
		val result = attachment.modify(pig) { it + 1 }

		if (result != 6) fail("Expected modify() to return the new value")
		if (attachment.get(pig) != 6) fail("Expected modify() to persist the new value")
		succeed()
	}

	@GameTest(template = EMPTY)
	fun GameTestHelper.testExtensionPropertyDelegateRoundTrip()
	{
		val pig = spawnWithNoFreeWill(EntityType.PIG, BlockPos(4, 2, 1))

		pig.testCounter = 42
		if (pig.testCounter != 42) fail("Expected the by-delegated extension property to read back what it just wrote")
		if (DataAttachmentTestFixtures.counter.get(pig) != 42) fail("Expected the extension property and the direct get() call to observe the same value")
		succeed()
	}

	@GameTest(template = EMPTY)
	fun GameTestHelper.testBlockEntityAttachmentRoundTrip()
	{
		val pos = BlockPos(5, 2, 1)
		setBlock(pos, Blocks.CHEST)
		val chest = getBlockEntity<ChestBlockEntity>(pos)
		val attachment = DataAttachmentTestFixtures.counter

		if (attachment.has(chest)) fail("Expected a freshly-placed block entity to have no explicitly-set value")
		attachment.set(chest, 7)
		if (attachment.get(chest) != 7) fail("Expected get() to return the value just set() on a block entity")
		if (!attachment.has(chest)) fail("Expected has() to be true after set() on a block entity")
		succeed()
	}

	@GameTest(template = EMPTY)
	fun GameTestHelper.testItemComponentAttachmentRoundTripsOnItemStack()
	{
		val stack = ItemStack(Items.STONE)
		val attachment = DataAttachmentTestFixtures.label

		if (attachment.get(stack) != "") fail("Expected a fresh ItemStack to read back the default value")
		if (attachment.has(stack)) fail("Expected a fresh ItemStack to have no explicitly-set value")

		attachment.set(stack, "hello")
		if (attachment.get(stack) != "hello") fail("Expected get() to return the value just set() on an ItemStack")
		if (!attachment.has(stack)) fail("Expected has() to be true after set() on an ItemStack")

		attachment.remove(stack)
		if (attachment.get(stack) != "") fail("Expected get() to revert to the default after remove()")
		succeed()
	}

	@GameTest(template = EMPTY)
	fun GameTestHelper.testUnexposedItemComponentAttachmentThrowsOnItemStack()
	{
		// counter wasn't declared with itemComponent = true, so there's no component type for it, and this throws a
		// NullPointerException.
		val stack = ItemStack(Items.STONE)
		try {
			DataAttachmentTestFixtures.counter.get(stack)
			fail("Expected NullPointerException reading an ItemStack through an attachment with no itemComponent")
		} catch (_: NullPointerException) {
			// expected
		}
		succeed()
	}

	@GameTest(template = EMPTY)
	fun GameTestHelper.testUnsupportedHolderThrowsIllegalArgumentException()
	{
		// A plain BlockPos is neither an attachment holder nor a DataComponentHolder.
		try {
			DataAttachmentTestFixtures.counter.get(BlockPos(0, 0, 0))
			fail("Expected IllegalArgumentException reading an unsupported holder type")
		} catch (_: IllegalArgumentException) {
			// expected
		}
		succeed()
	}
}
