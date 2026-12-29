package net.kernelpanicsoft.archie.events.gametest

import dev.architectury.event.Event
import dev.architectury.event.EventFactory
import dev.architectury.event.EventResult
import dev.architectury.platform.Mod
import net.kernelpanicsoft.archie.events.base.Handler
import net.kernelpanicsoft.archie.events.base.HandlerConstructor
import net.kernelpanicsoft.archie.gametest.platform.AGameTestPlatform
import net.kernelpanicsoft.archie.gametest.platform.AGameTestSide
import java.util.concurrent.CopyOnWriteArrayList

/**
 * The event for registering game tests. Register your mod with `AGametestEvents += MOD`, then listen to
 * [REGISTER_GAME_TEST].
 */
object AGametestEvents
{
	/** Fired during gametest registration runs; handlers should register test classes per [Mod]. */
	val REGISTER_GAME_TEST: Event<RegisterGameTestHandler> = EventFactory.createEventResult()

	// NeoForge starts several mods at the same time.
	private val mods: MutableList<Mod> = CopyOnWriteArrayList()

	/** Mods that opted into `archie-gametest`'s event plumbing via `AGametestEvents += MOD`. */
	val MODS: List<Mod>
		get() = mods

	fun register(mod: Mod)
	{
		mods.add(mod)
	}

	operator fun plusAssign(mod: Mod) = register(mod)

	/**
	 * Collects the test classes of a mod:
	 * ```kotlin
	 * server { register<ServerTests>() }
	 * client { register<ClientTests>() }
	 * common { register<SharedTests>() }
	 * ```
	 *
	 * @param all whether to collect the classes for both sides, instead of only those for the current one
	 */
	class ArchieGameTestBuilder(private val all: Boolean = false)
	{
		/** All classes collected so far across [server], [client], and [common] blocks. */
		val classes: MutableList<Class<*>> = mutableListOf()

		/** Declares gametest classes that should only be registered on the server side. */
		fun server(block: Environment.Server.() -> Unit)
		{
			Environment.Server(all).apply(block).also { classes.addAll(it.classes) }
		}

		/** Declares gametest classes that should only be registered on the client side. */
		fun client(block: Environment.Client.() -> Unit)
		{
			Environment.Client(all).apply(block).also { classes.addAll(it.classes) }
		}

		/** Declares gametest classes that should always be registered, regardless of side. */
		fun common(block: Environment.Common.() -> Unit)
		{
			Environment.Common().apply(block).also { classes.addAll(it.classes) }
		}

		/** Scopes [register] calls to classes that should be collected only when [predicate] holds. */
		sealed class Environment(private val predicate: () -> Boolean)
		{
			/** Classes registered in this environment scope. */
			val classes: MutableList<Class<*>> = mutableListOf()
			class Server(all: Boolean) : Environment({ all || AGameTestPlatform.side == AGameTestSide.SERVER })
			class Client(all: Boolean) : Environment({ all || AGameTestPlatform.side == AGameTestSide.CLIENT })
			class Common : Environment({ true })

			/** Adds [clazz] to [classes] if this environment's [predicate] currently holds. */
			fun <T> register(clazz: Class<T>)
			{
				if (!predicate()) return
				classes.add(clazz)
			}

			/** Registers the test class [T]. */
			inline fun <reified T> register()
			{
				register(T::class.java)
			}
		}
	}

	/** A handler of [REGISTER_GAME_TEST]. It's only called for the mod it was created for. */
	interface RegisterGameTestHandler : Handler<ArchieGameTestBuilder>
	{
		operator fun invoke(mod: Mod): EventResult

		companion object : HandlerConstructor<ArchieGameTestBuilder, RegisterGameTestHandler>
		{
			override fun create(
				mod: Mod,
				block: ArchieGameTestBuilder.() -> Unit
			): RegisterGameTestHandler
			{
				return RegisterGameTestHandlerImpl(mod, block)
			}

			class RegisterGameTestHandlerImpl internal constructor(
				private val mod: Mod,
				private val registerGameTests: ArchieGameTestBuilder.() -> Unit
			) : RegisterGameTestHandler
			{
				override operator fun invoke(mod: Mod): EventResult
				{
					if (this.mod != mod)
						return EventResult.pass()

					ArchieGameTestBuilder().apply(registerGameTests).classes.forEach { clazz ->
						AGameTestPlatform.register(clazz, mod)
					}
					return EventResult.interruptDefault()
				}
			}
		}
	}
}
