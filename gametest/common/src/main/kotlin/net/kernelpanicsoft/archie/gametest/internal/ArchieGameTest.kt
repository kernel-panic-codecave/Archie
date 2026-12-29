package net.kernelpanicsoft.archie.gametest.internal

import net.kernelpanicsoft.archie.Archie
import net.kernelpanicsoft.archie.events.gametest.AGametestEvents
import net.kernelpanicsoft.archie.gametest.AGameTestEventObject
import net.kernelpanicsoft.archie.gametest.internal.tests.ArchieFluidHandlerTests
import net.kernelpanicsoft.archie.gametest.internal.tests.ArchieItemHandlerTests
import net.kernelpanicsoft.archie.gametest.internal.tests.BlockEntityNBTHolderTests
import net.kernelpanicsoft.archie.gametest.internal.tests.BlockEntityStateManagerTests
import net.kernelpanicsoft.archie.gametest.internal.tests.ClientModelGameTest
import net.kernelpanicsoft.archie.gametest.internal.tests.ComposeRenderingTests
import net.kernelpanicsoft.archie.gametest.internal.tests.InputComponentsGameTest
import net.kernelpanicsoft.archie.gametest.internal.tests.LayoutComponentsGameTest
import net.kernelpanicsoft.archie.gametest.internal.tests.NodeTreeViewGameTest
import net.kernelpanicsoft.archie.gametest.internal.tests.SyncedStateGameTest
import net.kernelpanicsoft.archie.gametest.internal.tests.ModalComponentsGameTest
import net.kernelpanicsoft.archie.gametest.internal.tests.TreeSerializationGameTest

/**
 * An empty structure, for tests that don't need one: `@GameTest(template = EMPTY)`. The id is complete, including the
 * namespace, and `GameTestRegistryMixin` keeps NeoForge from adding another.
 */
const val EMPTY = "archie:gametest/empty"

/** Registers Archie's own tests. */
internal fun AGametestEvents.ArchieGameTestBuilder.archieGameTests()
{
	common {

	}
	client {
		register<ComposeRenderingTests>()
		register<InputComponentsGameTest>()
		register<LayoutComponentsGameTest>()
		register<NodeTreeViewGameTest>()
		register<ClientModelGameTest>()
		register<ModalComponentsGameTest>()
		register<SyncedStateGameTest>()
		register<TreeSerializationGameTest>()
	}
	server {
		register<BlockEntityStateManagerTests>()
		register<BlockEntityNBTHolderTests>()
		register<ArchieItemHandlerTests>()
		register<ArchieFluidHandlerTests>()
	}
}

/**
 * Registration entry point for Archie's internal GameTest suite, hooked into [AGametestEvents]'s
 * GameTest registration handler for [Archie.MOD].
 */
internal object ArchieGameTest : AGameTestEventObject(Archie.MOD)
{
	override fun AGametestEvents.ArchieGameTestBuilder.handler() = archieGameTests()
}