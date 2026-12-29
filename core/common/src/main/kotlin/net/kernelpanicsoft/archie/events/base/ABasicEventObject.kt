package net.kernelpanicsoft.archie.events.base

import dev.architectury.event.Event

/**
 * Handles an Architectury [event]. Use [AEventObject] for events that are handled per mod.
 *
 * @param T the event's listener type
 */
abstract class ABasicEventObject<T>()
{
	/** The underlying Architectury event this wrapper registers [handler] with. */
	abstract val event: Event<T>

	/** The listener registered with [event] by [init]. */
	abstract val handler: T

	/** Registers [handler] with [event]. Not idempotent; call once during initialization. */
	fun init()
	{
		event.register(handler)
	}
}