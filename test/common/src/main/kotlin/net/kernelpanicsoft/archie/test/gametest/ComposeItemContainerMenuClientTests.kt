package net.kernelpanicsoft.archie.test.gametest

import dev.architectury.registry.menu.MenuRegistry
import net.kernelpanicsoft.archie.gametest.*
import net.kernelpanicsoft.archie.gui.blockentity.BlockEntityStatePacket.SerializedValue
import net.kernelpanicsoft.archie.gui.blockentity.toSerializedValue
import net.kernelpanicsoft.archie.gui.item.ItemUpdatePacket
import net.kernelpanicsoft.archie.gui.item.PlayerInventoryItemAccess
import net.kernelpanicsoft.archie.networking.ArchieNetworkChannel
import net.kernelpanicsoft.archie.test.TestItemContainerScreen
import net.kernelpanicsoft.archie.test.TestItemMenu
import net.kernelpanicsoft.archie.transfer.ArchieItemStorage
import net.minecraft.network.chat.Component
import net.minecraft.world.SimpleMenuProvider
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items

/**
 * Tests that the slot of the item [TestItemMenu] was opened from can't be used. The menu gets its slots once the client has
 * sent their layout, so this opens it in a real client. [ComposeItemContainerMenuTests] covers what a server alone can.
 */
@Suppress("unused")
class ComposeItemContainerMenuClientTests
{
	@ClientGameTest
	fun ClientGameTestContext.testExcludedSlotBehaviorViaRealMenuOpen()
	{
		withWorld {
			withSingleplayer {
				waitForPlayer()

				server.runOnServer { minecraftServer ->
					val player = minecraftServer.playerList.players.first()
					player.inventory.setItem(0, ItemStack(Items.PAPER))
					MenuRegistry.openExtendedMenu(
						player,
						SimpleMenuProvider(
							{ id, inv, p -> TestItemMenu(id, inv, PlayerInventoryItemAccess(p, 0, Items.PAPER)) },
							Component.literal("Test Item Menu"),
						),
					) { buf -> buf.writeVarInt(0) }
				}

				clientContext.waitForScreen<TestItemContainerScreen>()
				clientContext.waitForComposeIdle()
				// Until the slot layout has reached the server and the menu there has its slots.
				clientContext.waitTicks(2)

				server.runOnServer { minecraftServer ->
					val player = minecraftServer.playerList.players.first()
					val menu = player.containerMenu as? TestItemMenu
						?: error("Expected the player's current menu to be a TestItemMenu, was ${player.containerMenu}")

					val excludedSlot = menu.slots.firstOrNull { it.container === player.inventory && it.containerSlot == 0 }
						?: error("Expected a player-inventory slot bound to container index 0 among ${menu.slots.size} slots")
					if (excludedSlot.mayPlace(ItemStack(Items.STONE))) fail("Expected the excluded slot to reject placement")
					if (excludedSlot.mayPickup(player)) fail("Expected the excluded slot to reject pickup")

					val excludedIndex = menu.slots.indexOf(excludedSlot)
					val result = menu.quickMoveStack(player, excludedIndex)
					if (!result.isEmpty) fail("Expected quickMoveStack on the excluded slot to return an empty stack, got $result")
				}
			}
		}
	}

	/** Otherwise a modified client could create items. */
	@ClientGameTest
	fun ClientGameTestContext.testEditsToStoragesAreRefused()
	{
		withWorld {
			withSingleplayer {
				waitForPlayer()

				server.runOnServer { minecraftServer ->
					val player = minecraftServer.playerList.players.first()
					player.inventory.setItem(0, ItemStack(Items.PAPER))
					MenuRegistry.openExtendedMenu(
						player,
						SimpleMenuProvider(
							{ id, inv, p -> TestItemMenu(id, inv, PlayerInventoryItemAccess(p, 0, Items.PAPER)) },
							Component.literal("Test Item Menu"),
						),
					) { buf -> buf.writeVarInt(0) }
				}

				clientContext.waitForScreen<TestItemContainerScreen>()
				clientContext.waitForComposeIdle()
				// Until the slot layout has reached the server and the menu there has its slots.
				clientContext.waitTicks(2)

				clientContext.runOnClient {
					val diamonds = ArchieItemStorage(1).apply { get(0).set(ItemStack(Items.DIAMOND, 64)) }
					val containerId = it.player!!.containerMenu.containerId
					fun send(name: String, value: SerializedValue) =
						ArchieNetworkChannel.toServer(ItemUpdatePacket.singleUpdate(containerId, name, value))
					send("synced_items", diamonds.toSerializedValue(ArchieItemStorage.serializer()))
					send("counter", SerializedValue.IntValue(3))
				}
				clientContext.waitTicks(5)

				server.runOnServer { minecraftServer ->
					val menu = minecraftServer.playerList.players.first().containerMenu as TestItemMenu
					if (!menu.syncedItems.get(0).getItem().isEmpty) fail("Expected the storage not to change")
					if (menu.counter != 3) fail("Expected an ordinary field to be changed, was ${menu.counter}")
				}
				val shown = clientContext.computeOnClient {
					val state = (it.player!!.containerMenu as TestItemMenu).itemState
					state.observeProperty("syncedItems", ArchieItemStorage.serializer()).value?.get(0)?.getItem()?.isEmpty
				}
				if (shown == false) fail("Expected the client to be sent the real value again")
			}
		}
	}
}
