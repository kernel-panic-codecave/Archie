package net.kernelpanicsoft.archie.gui.item

import dev.architectury.event.events.common.TickEvent
import org.slf4j.LoggerFactory
import java.util.concurrent.CopyOnWriteArraySet

private val LOGGER = LoggerFactory.getLogger(ItemStateManager::class.java)

/**
 * Syncs open item menus every server tick, and closes those whose item is gone. Minecraft itself only
 * checks when the player clicks.
 */
object ItemStateManager {
	private val openMenus: MutableSet<ComposeItemContainerMenu<*>> = CopyOnWriteArraySet()

	/** Starts syncing every server tick. Call once during mod init. */
	fun init() {
		TickEvent.SERVER_POST.register {
			val currentTick = it.tickCount.toLong()
			// Caught so that one failing menu doesn't stop the others from syncing.
			openMenus.forEach { menu ->
				try {
					menu.tickSync(currentTick)
				} catch (e: Exception) {
					LOGGER.error("Error syncing item container menu $menu", e)
				}
			}
		}
	}

	/** Starts syncing [menu]. */
	fun register(menu: ComposeItemContainerMenu<*>) {
		openMenus += menu
	}

	/** Stops syncing [menu]. */
	fun unregister(menu: ComposeItemContainerMenu<*>) {
		openMenus -= menu
	}
}
