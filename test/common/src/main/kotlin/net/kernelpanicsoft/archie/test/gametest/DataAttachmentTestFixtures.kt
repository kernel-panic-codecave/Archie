package net.kernelpanicsoft.archie.test.gametest

import net.kernelpanicsoft.archie.serialization.AttachmentRegistry
import net.kernelpanicsoft.archie.serialization.attachment
import net.kernelpanicsoft.archie.test.ArchieTest
import net.minecraft.core.BlockPos
import net.minecraft.world.entity.Entity

/**
 * The attachments for [DataAttachmentTests]: [counter] for entities and block entities, and [label] for items.
 *
 * They have to be registered when the mod is loaded, and not in a test.
 */
internal object DataAttachmentTestFixtures : AttachmentRegistry(ArchieTest.MOD_ID)
{
	val counter by intAttachment(sync = true, copyOnDeath = true, default = { 0 })
	val home by attachment<BlockPos> { BlockPos.ZERO }
	val label by stringAttachment(itemComponent = true, default = { "" })
}

/** Uses the attachment as a delegate, the way a mod would. */
internal var Entity.testCounter by DataAttachmentTestFixtures.counter
