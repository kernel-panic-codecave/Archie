package net.kernelpanicsoft.archie.gametest

import net.kernelpanicsoft.archie.events.gametest.AGametestEvents
import net.kernelpanicsoft.archie.events.base.AEventObject
import dev.architectury.event.Event
import dev.architectury.platform.Mod

/** Registers a mod's game tests. Extend it, and register the test classes in [handler]. */
abstract class AGameTestEventObject(mod: Mod) :
	AEventObject<AGametestEvents.ArchieGameTestBuilder, AGametestEvents.RegisterGameTestHandler, AGametestEvents.RegisterGameTestHandler.Companion>(
		mod
	)
{
	override val event: Event<AGametestEvents.RegisterGameTestHandler> = AGametestEvents.REGISTER_GAME_TEST
	override val handlerConstructor: AGametestEvents.RegisterGameTestHandler.Companion = AGametestEvents.RegisterGameTestHandler.Companion
}
