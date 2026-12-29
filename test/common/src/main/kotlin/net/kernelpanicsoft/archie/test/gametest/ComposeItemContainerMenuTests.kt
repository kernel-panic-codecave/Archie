package net.kernelpanicsoft.archie.test.gametest

import earth.terrarium.common_storage_lib.storage.base.UpdateManager
import net.kernelpanicsoft.archie.gui.item.PlayerInventoryItemAccess
import net.kernelpanicsoft.archie.gametest.internal.EMPTY
import net.kernelpanicsoft.archie.test.TestItemMenu
import net.minecraft.gametest.framework.GameTest
import net.minecraft.gametest.framework.GameTestHelper
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
import net.minecraft.world.level.GameType

/**
 * Tests [net.kernelpanicsoft.archie.gui.item.ComposeItemContainerMenu] with a [TestItemMenu].
 *
 * Each test has to call `menu.removed(player)` at the end, unless the menu closes by itself. It would otherwise stay in
 * [net.kernelpanicsoft.archie.gui.item.ItemStateManager] and be ticked during later tests.
 *
 * The menu has no slots here, as those need a client. [ComposeItemContainerMenuClientTests] covers them.
 */
@Suppress("unused")
class ComposeItemContainerMenuTests
{
	@GameTest(template = EMPTY)
	fun GameTestHelper.testSlotContentPersistsThroughHolder()
	{
		val player = makeMockPlayer(GameType.CREATIVE)
		player.inventory.setItem(0, ItemStack(Items.PAPER))
		val menu = TestItemMenu(1, player.inventory, PlayerInventoryItemAccess(player, 0, Items.PAPER))

		menu.items[0].set(ItemStack(Items.DIAMOND, 5))
		// Setting a slot's item only changes it in memory. In a real menu, the slot saves it.
		UpdateManager.batch(menu.items)

		// A second menu for the same item, which loads what the first one saved.
		val reloaded = TestItemMenu(11, player.inventory, PlayerInventoryItemAccess(player, 0, Items.PAPER))
		val item = reloaded.items[0].getItem()
		menu.removed(player)
		reloaded.removed(player)
		if (item.item != Items.DIAMOND || item.count != 5)
			fail("Expected the item written through menu.items to persist onto the real backing stack, got $item")
		succeed()
	}

	@GameTest(template = EMPTY)
	fun GameTestHelper.testStillValidReflectsItemAccess()
	{
		val player = makeMockPlayer(GameType.CREATIVE)
		player.inventory.setItem(0, ItemStack(Items.PAPER))
		val menu = TestItemMenu(4, player.inventory, PlayerInventoryItemAccess(player, 0, Items.PAPER))

		val initiallyValid = menu.stillValid(player)
		player.inventory.setItem(0, ItemStack(Items.STONE))
		val validAfterCorruption = menu.stillValid(player)
		menu.removed(player)

		if (!initiallyValid) fail("Expected stillValid to be true while the backing stack still matches")
		if (validAfterCorruption) fail("Expected stillValid to be false once the backing stack no longer matches")
		succeed()
	}

	@GameTest(template = EMPTY)
	fun GameTestHelper.testSyncedFieldRegistersSerializer()
	{
		val player = makeMockPlayer(GameType.CREATIVE)
		player.inventory.setItem(0, ItemStack(Items.PAPER))
		val menu = TestItemMenu(5, player.inventory, PlayerInventoryItemAccess(player, 0, Items.PAPER))

		val registered = menu.itemState.propertySerializers.containsKey("counter")
		menu.removed(player)

		if (!registered)
			fail("Expected the @Sync-annotated `counter` field to have registered a serializer in itemState at declaration time")
		succeed()
	}

	@GameTest(template = EMPTY)
	fun GameTestHelper.testItemStateManagerForceClosesInvalidMenu()
	{
		val player = makeMockPlayer(GameType.CREATIVE)
		player.inventory.setItem(0, ItemStack(Items.PAPER))
		val menu = TestItemMenu(6, player.inventory, PlayerInventoryItemAccess(player, 0, Items.PAPER))
		player.containerMenu = menu

		// The menu is no longer valid now. ItemStateManager should close it by itself, so there's no removed() here.
		player.inventory.setItem(0, ItemStack(Items.STONE))

		succeedWhen {
			if (player.containerMenu === menu) fail("Expected ItemStateManager's tick loop to force-close the menu via player.closeContainer() once itemAccess reports it invalid")
		}
	}
}
