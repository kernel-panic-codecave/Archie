package net.kernelpanicsoft.archie.events.datagen

import dev.architectury.event.Event
import dev.architectury.event.EventFactory
import dev.architectury.event.EventResult
import dev.architectury.platform.Mod
import net.kernelpanicsoft.archie.data.ADataGenerator
import net.kernelpanicsoft.archie.events.base.Handler
import net.kernelpanicsoft.archie.events.base.HandlerConstructor
import java.util.concurrent.CopyOnWriteArrayList

/** The event for generating data. Register your mod with `ADatagenEvents += MOD`, then listen to [GATHER_DATA]. */
object ADatagenEvents
{
	/** Fired during datagen runs; handlers should gate by owning [Mod]. */
	val GATHER_DATA: Event<GatherDataHandler> = EventFactory.createEventResult()

	// NeoForge starts several mods at the same time.
	private val mods: MutableList<Mod> = CopyOnWriteArrayList()

	/** Mods that opted into `archie-datagen`'s event plumbing via `ADatagenEvents += MOD`. */
	val MODS: List<Mod>
		get() = mods

	fun register(mod: Mod)
	{
		mods.add(mod)
	}

	operator fun plusAssign(mod: Mod) = register(mod)

	/** A handler of [GATHER_DATA]. It's only called for the mod it was created for. */
	interface GatherDataHandler : Handler<ADataGenerator>
	{
		operator fun invoke(dataGenerator: ADataGenerator): EventResult

		companion object : HandlerConstructor<ADataGenerator, GatherDataHandler>
		{
			override fun create(mod: Mod, block: ADataGenerator.() -> Unit): GatherDataHandler
			{
				return GatherDataHandlerImpl(mod, block)
			}

			class GatherDataHandlerImpl internal constructor(
				private val mod: Mod,
				private val gatherData: ADataGenerator.() -> Unit
			) :
				GatherDataHandler
			{
				override operator fun invoke(dataGenerator: ADataGenerator): EventResult
				{
					if (this.mod != dataGenerator.mod)
						return EventResult.pass()
					dataGenerator.gatherData()
					return EventResult.interruptDefault()
				}
			}
		}
	}
}
