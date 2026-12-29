@file:OptIn(ExperimentalSerializationApi::class)

package net.kernelpanicsoft.archie.config

import dev.architectury.event.events.client.ClientPlayerEvent
import dev.architectury.event.events.common.LifecycleEvent
import dev.architectury.event.events.common.PlayerEvent
import dev.architectury.platform.Mod
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import net.kernelpanicsoft.archie.config.ConfigSpec.Server.Companion.CONFIG_DIR
import net.kernelpanicsoft.archie.gui.util.KColor
import net.kernelpanicsoft.archie.networking.NetworkChannel
import net.kernelpanicsoft.archie.serialization.SerializationManager
import net.kernelpanicsoft.archie.util.foldEnv
import net.kernelpanicsoft.archie.util.rem
import net.kernelpanicsoft.archie.util.sendSystemMessage
import net.minecraft.network.chat.Component
import net.minecraft.server.level.ServerPlayer
import java.nio.file.Files
import java.nio.file.Path

/** One entry's current bytes, pushed server->client and (for a permitted edit) client->server, over a synchronized collection's shared channel. */
@Serializable
internal data class EntrySync(val entryId: String, val data: ByteArray)
{
	override fun equals(other: Any?): Boolean
	{
		if (this === other) return true
		if (other !is EntrySync) return false
		return entryId == other.entryId && data.contentEquals(other.data)
	}

	override fun hashCode(): Int = 31 * entryId.hashCode() + data.contentHashCode()
}

/** Tells clients an entry was deleted server-side, over a synchronized collection's shared channel. */
@Serializable
internal data class EntryRemoved(val entryId: String)

/**
 * A folder of configs that can be added and removed while the game runs, one file each. Use
 * [ConfigSpecList] or [ConfigSpecMap].
 *
 * It can be nested in a [ConfigContainer] or [ConfigGroup] as an `object`, or declared as a field with
 * [DataSpec.configSpecList] or [DataSpec.configSpecMap]. As a field, its folder is next to the file of the
 * config it's in.
 *
 * [add] and [remove] take effect immediately. Changes made in the config screen take effect when it's
 * saved.
 *
 * @param directory the name of the folder, [id] by default
 * @param synchronized whether the server decides which entries exist and what they contain, and sends them
 *   to clients. Use it when [factory] creates [ConfigSpec.Server]s.
 * @param factory creates the entry with a given id, which is its file name without the extension
 */
@Suppress("unused")
sealed class ConfigSpecCollection<T : ConfigSpec>(
	override val title: Component,
	override val id: String = title.string.toSnakeCase(),
	val directory: String = id,
	val synchronized: Boolean = false,
	private val factory: (entryId: String) -> T,
) : ConfigNode
{
	protected val backing: LinkedHashMap<String, T> = linkedMapOf()

	/**
	 * The folder this collection's folder is in. Set by its owner before [init]. For a [synchronized]
	 * collection in a container it's set again once the world is known, see [deferScanToServerStart].
	 */
	internal lateinit var baseFolder: () -> Path

	private lateinit var channel: NetworkChannel
	private var networkRegistered = false
	private var serverStartDeferred = false

	private fun resolvedDirectory(): Path = baseFolder().resolve(directory)

	private fun encode(entry: T): ByteArray = SerializationManager.cbor.encodeToByteArray(entry.serializer, entry)

	/** Builds and wires (but doesn't persist) a new entry for [entryId]. */
	private fun createEntry(entryId: String): T = factory(entryId).also { entry ->
		entry.configFolder = resolvedDirectory()
		entry.filenamePrefixed = false
		if (synchronized)
		{
			entry.partOfCollection = true
			entry.collectionSync = { channel.toServer(EntrySync(entry.id, encode(entry))) }
		}
		entry.init()
	}

	private var scratchCounter = 0

	/** Creates an entry for the config screen's "+" button. It's only saved by [reconcile]. */
	internal fun createScratchEntry(): T
	{
		var candidate: String
		do candidate = "new_${scratchCounter++}" while (candidate in backing)
		return createEntry(candidate)
	}

	/** Loads an entry from each file in the folder. Entries that already exist are left as they are. */
	internal fun init()
	{
		val dir = resolvedDirectory()
		if (!Files.isDirectory(dir)) return
		Files.list(dir).use { stream ->
			stream
				.filter { Files.isRegularFile(it) && !it.fileName.toString().endsWith(".corrupted") }
				.forEach { path ->
					val entryId = path.fileName.toString().substringBeforeLast('.')
					if (entryId !in backing)
						backing[entryId] = createEntry(entryId).also { it.load() }
				}
		}
	}

	/**
	 * Sets up syncing if the collection is [synchronized]. Must run on client and server while mods are
	 * loading, since channels can't be added once players have joined. For the same reason all entries share
	 * one channel.
	 */
	internal fun registerNetwork(mod: Mod, channelId: String)
	{
		if (!synchronized || networkRegistered) return
		networkRegistered = true
		channel = NetworkChannel(mod % channelId)
		channel.serverbound<EntrySync> { packet, ctx ->
			val player = ctx.player as ServerPlayer
			val entry = backing[packet.entryId] ?: return@serverbound
			if (player.hasPermissions(3))
			{
				SerializationManager.cbor.decodeFromByteArray(entry.serializer, packet.data)
				entry.save()
				channel.toAllPlayers(packet)
			}
			else
			{
				player.sendSystemMessage {
					style {
						color = KColor.RED.toTextColor()
						underlined = true
					}
					translate("archie.networking.config.no_permissions")
				}
				channel.toPlayer(player, EntrySync(packet.entryId, encode(entry)))
			}
		}
		channel.clientbound<EntrySync> { packet, _ ->
			val entry = backing.getOrPut(packet.entryId) { createEntry(packet.entryId) }
			SerializationManager.cbor.decodeFromByteArray(entry.serializer, packet.data)
			entry.isLoaded = true
			entry.save()
		}
		channel.clientbound<EntryRemoved> { packet, _ ->
			backing.remove(packet.entryId)?.deleteFile()
		}
		channel.register()
		foldEnv(
			client = {
				ClientPlayerEvent.CLIENT_PLAYER_QUIT.register { backing.clear() }
			},
			server = {
				PlayerEvent.PLAYER_JOIN.register { player ->
					if (!player.server.isSingleplayer)
						backing.values.forEach { channel.toPlayer(player, EntrySync(it.id, encode(it))) }
				}
			}
		)
	}

	/**
	 * Makes a [synchronized] collection load when the server starts, from the world's `serverconfig` folder.
	 * Clients that aren't hosting never get there, and receive the entries when they join.
	 */
	internal fun deferScanToServerStart(mod: Mod, segments: List<String>)
	{
		if (!synchronized || serverStartDeferred) return
		serverStartDeferred = true
		LifecycleEvent.SERVER_BEFORE_START.register { server ->
			backing.clear()
			baseFolder = { (listOf(mod.modId) + segments).fold(server.getWorldPath(CONFIG_DIR)) { acc, seg -> acc.resolve(seg) } }
			init()
		}
	}

	/**
	 * Applies the changes made in the config screen: deletes entries that aren't in [current], and saves those
	 * that are new. The entries' fields are saved by their own screens. If the collection is [synchronized],
	 * only call this on the server.
	 */
	internal fun reconcile(current: Collection<T>)
	{
		val stillPresent = current.map { System.identityHashCode(it) }.toSet()
		backing.entries.filter { System.identityHashCode(it.value) !in stillPresent }
			.map { it.key }
			.forEach { remove(it) }
		current.forEach { entry ->
			if (backing.values.none { it === entry })
			{
				entry.save()
				backing[entry.id] = entry
				if (synchronized) channel.toAllPlayers(EntrySync(entry.id, encode(entry)))
			}
		}
	}

	/** Creates an entry and saves it. If the collection is [synchronized], only call this on the server. */
	fun add(entryId: String): T
	{
		require(entryId !in backing) { "'$id' already has an entry named '$entryId'" }
		val entry = createEntry(entryId)
		entry.save()
		backing[entryId] = entry
		if (synchronized) channel.toAllPlayers(EntrySync(entryId, encode(entry)))
		return entry
	}

	/**
	 * Deletes an entry and its file. Does nothing if there's no such entry. If the collection is
	 * [synchronized], only call this on the server.
	 */
	fun remove(entryId: String)
	{
		backing.remove(entryId)?.deleteFile() ?: return
		if (synchronized) channel.toAllPlayers(EntryRemoved(entryId))
	}
}

/** A [ConfigSpecCollection] exposed as an ordered [entries] list. */
class ConfigSpecList<T : ConfigSpec>(
	title: Component,
	id: String = title.string.toSnakeCase(),
	directory: String = id,
	synchronized: Boolean = false,
	factory: (entryId: String) -> T,
) : ConfigSpecCollection<T>(title, id, directory, synchronized, factory)
{
	/** The current entries, in discovery/insertion order. */
	val entries: List<T> get() = backing.values.toList()
}

/** A [ConfigSpecCollection] exposed as a [entries] map keyed by each entry's id (its filename). */
class ConfigSpecMap<T : ConfigSpec>(
	title: Component,
	id: String = title.string.toSnakeCase(),
	directory: String = id,
	synchronized: Boolean = false,
	factory: (entryId: String) -> T,
) : ConfigSpecCollection<T>(title, id, directory, synchronized, factory)
{
	/** The current entries, keyed by id. */
	val entries: Map<String, T> get() = backing.toMap()
}
