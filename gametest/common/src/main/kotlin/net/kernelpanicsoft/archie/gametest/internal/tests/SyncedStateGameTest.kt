package net.kernelpanicsoft.archie.gametest.internal.tests

import kotlinx.serialization.builtins.serializer
import net.kernelpanicsoft.archie.gametest.ClientGameTest
import net.kernelpanicsoft.archie.gametest.ClientGameTestContext
import net.kernelpanicsoft.archie.gui.blockentity.BlockEntityStatePacket.SerializedValue
import net.kernelpanicsoft.archie.gui.blockentity.ComposeBlockEntityState
import net.kernelpanicsoft.archie.gui.blockentity.toSerializedValue
import net.kernelpanicsoft.archie.gui.item.ComposeItemState
import net.kernelpanicsoft.archie.transfer.ArchieEnergyStorage
import net.minecraft.core.BlockPos

/**
 * Tests of the client's synced state. They run on the title screen, where sending a packet throws, so
 * they also fail if a value from the server is sent back to it.
 */
@Suppress("unused")
class SyncedStateGameTest {
	@ClientGameTest
	fun ClientGameTestContext.serverValuesAreNotSentBack() {
		val values = computeOnClient {
			val block = ComposeBlockEntityState(BlockPos.ZERO)
			val blockValue = block.observeProperty("burnTime", Int.serializer(), 0)
			block.updateProperty("burn_time", SerializedValue.IntValue(5))

			val item = ComposeItemState(0)
			val itemValue = item.observeProperty("burnTime", Int.serializer(), 0)
			item.updateProperty("burn_time", SerializedValue.IntValue(6))
			blockValue.value to itemValue.value
		}
		assertEquals(5 to 6, values)
	}

	@ClientGameTest
	fun ClientGameTestContext.valuesReceivedBeforeObservingAreDecoded() {
		val stored = computeOnClient {
			val sent = ArchieEnergyStorage(100).apply { set(40) }
			val state = ComposeBlockEntityState(BlockPos.ZERO)
			state.updateProperty("energy", sent.toSerializedValue(ArchieEnergyStorage.serializer()))
			state.observeProperty("energy", ArchieEnergyStorage.serializer()).value?.getStoredAmount()
		}
		assertEquals(40L, stored)
	}
}
