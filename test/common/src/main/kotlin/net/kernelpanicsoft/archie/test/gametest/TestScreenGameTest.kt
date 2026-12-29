package net.kernelpanicsoft.archie.test.gametest

import net.kernelpanicsoft.archie.gametest.*
import net.kernelpanicsoft.archie.gui.blockentity.BlockEntityStateManager
import net.kernelpanicsoft.archie.gui.blockentity.BlockEntityStatePacket.SerializedValue
import net.kernelpanicsoft.archie.gui.blockentity.BlockEntityUpdatePacket
import net.kernelpanicsoft.archie.gui.blockentity.getOrCreateBlockEntityState
import net.kernelpanicsoft.archie.gui.blockentity.toSerializedValue
import net.kernelpanicsoft.archie.networking.ArchieNetworkChannel
import net.kernelpanicsoft.archie.test.BlockRegistry
import net.kernelpanicsoft.archie.test.TestScreen
import net.kernelpanicsoft.archie.test.TestTile
import net.kernelpanicsoft.archie.transfer.ArchieEnergyStorage

/** Opens [TestScreen] through its block's menu, and uses one of its dialogs. */
@Suppress("unused")
class TestScreenGameTest {
    @ClientGameTest
    fun ClientGameTestContext.testShowcaseScreenOpensAndConfirmDialogRoundTrips() {
        withWorld {
            withSingleplayer {
                val player = waitForPlayer()
                val pos = player.blockPosition().above()
                placeTileAndWaitForScreen<TestTile, TestScreen>(pos, BlockRegistry.TestBlock.defaultBlockState()) {
                    assertEquals(1, layerCount) {
                        "Expected only the base layer right after opening the showcase screen"
                    }

                    node("Button", layer = LayerSelector.Base) { click() }

                    waitFor { _ -> layerCount == 2 }
                    assertEquals(2, layerCount) {
                        "Expected a modal ConfirmDialog layer after clicking the sync button"
                    }

                    node("Button", layer = LayerSelector.Top) { click() }

                    waitFor { _ -> layerCount == 1 }
                    assertEquals(1, layerCount) {
                        "Expected the ConfirmDialog to close after confirming"
                    }
                }
            }
        }
    }

    /** A block's menu closes when the player is too far away, or the block is gone. */
    @ClientGameTest
    fun ClientGameTestContext.testMenuClosesWhenOutOfReachOrBroken() {
        withWorld {
            withSingleplayer {
                val player = waitForPlayer()
                val pos = player.blockPosition().above()
                val state = BlockRegistry.TestBlock.defaultBlockState()

                placeTileAndWaitForScreen<TestTile, TestScreen>(pos, state) {}
                clientContext.waitTicks(5)
                assertTrue(clientContext.computeOnClient { it.screen is TestScreen }) { "Expected the menu to stay open next to the block" }

                server.runOnServer {
                    it.playerList.players.first().teleportTo(pos.x + 20.5, pos.y.toDouble(), pos.z + 0.5)
                }
                clientContext.waitFor { it.screen == null }

                server.runOnServer {
                    it.playerList.players.first().teleportTo(pos.x + 1.5, pos.y.toDouble(), pos.z + 0.5)
                }
                clientContext.waitTicks(5)
                placeTileAndWaitForScreen<TestTile, TestScreen>(pos, state) {}
                server.runOnServer { it.overworld().removeBlock(pos, false) }
                clientContext.waitFor { it.screen == null }
            }
        }
    }

    /** The server only accepts edits to a block entity from a player who has its menu open. */
    @ClientGameTest
    fun ClientGameTestContext.testEditsNeedTheMenuOpen() {
        withWorld {
            withSingleplayer {
                val player = waitForPlayer()
                val pos = player.blockPosition().above()
                val state = BlockRegistry.TestBlock.defaultBlockState()
                fun send(text: String) {
                    clientContext.runOnClient {
                        ArchieNetworkChannel.toServer(
                            BlockEntityUpdatePacket.singleUpdate(pos, "test", SerializedValue.StringValue(text)),
                        )
                    }
                    clientContext.waitTicks(5)
                }
                fun stored() = server.computeOnServer { (it.overworld().getBlockEntity(pos) as TestTile).test }

                server.runOnServer {
                    it.overworld().setBlockAndUpdate(pos, state)
                    // As if another player had the menu open.
                    BlockEntityStateManager.registerBlockEntity(it.overworld().getBlockEntity(pos)!!)
                }
                send("closed")
                assertEquals("", stored()) { "Expected an edit without the menu open to be ignored" }

                placeTileAndWaitForScreen<TestTile, TestScreen>(pos, state) {}
                send("open")
                assertEquals("open", stored()) { "Expected an edit with the menu open to be stored" }
            }
        }
    }

    /** Clients can change ordinary synced fields, but not storages. */
    @ClientGameTest
    fun ClientGameTestContext.testEditsToStoragesAreRefused() {
        withWorld {
            withSingleplayer {
                val pos = waitForPlayer().blockPosition().above()
                placeTileAndWaitForScreen<TestTile, TestScreen>(pos, BlockRegistry.TestBlock.defaultBlockState()) {}
                fun <T> onTile(block: (TestTile) -> T): T = server.computeOnServer { block(it.overworld().getBlockEntity(pos) as TestTile) }
                fun shownEnergy() = clientContext.computeOnClient {
                    getOrCreateBlockEntityState(pos).observeProperty("energy", ArchieEnergyStorage.serializer()).value?.getStoredAmount()
                }
                /** Sends an edit, and returns whether the chunk has to be saved afterwards. */
                fun send(name: String, value: SerializedValue): Boolean {
                    server.runOnServer { it.overworld().getChunkAt(pos).isUnsaved = false }
                    clientContext.runOnClient {
                        // What a screen that sets the field shows until the server answers.
                        getOrCreateBlockEntityState(pos).updateProperty(name, value)
                        ArchieNetworkChannel.toServer(BlockEntityUpdatePacket.singleUpdate(pos, name, value))
                    }
                    clientContext.waitTicks(5)
                    return server.computeOnServer { it.overworld().getChunkAt(pos).isUnsaved }
                }

                onTile { it.energy.set(10) }
                clientContext.waitTicks(5)
                assertEquals(10L, shownEnergy())

                send("energy", ArchieEnergyStorage(100).apply { set(77) }.toSerializedValue(ArchieEnergyStorage.serializer()))
                assertEquals(10L, onTile { it.energy.getStoredAmount() }) { "Expected the storage not to change" }
                assertEquals(10L, shownEnergy()) { "Expected the client to be sent the real value again" }
                // A value of the wrong type must not get around it.
                send("energy", SerializedValue.IntValue(77))
                assertEquals(10L, onTile { it.energy.getStoredAmount() })
                assertEquals(10L, shownEnergy())

                assertTrue(send("test", SerializedValue.StringValue("edited"))) { "Expected an edit to be saved with the chunk" }
                assertEquals("edited", onTile { it.test })

                send("note", SerializedValue.StringValue("text"))
                assertEquals("text", onTile { it.note })
                send("note", SerializedValue.NullValue)
                assertEquals(null, onTile { it.note }) { "Expected a nullable field to accept null" }
                send("test", SerializedValue.NullValue)
                assertEquals("edited", onTile { it.test }) { "Expected other fields to refuse null" }
            }
        }
    }
}
