package net.kernelpanicsoft.archie.config

import dev.architectury.event.events.client.ClientLifecycleEvent
import dev.architectury.event.events.client.ClientPlayerEvent
import dev.architectury.event.events.common.LifecycleEvent
import dev.architectury.event.events.common.PlayerEvent
import net.kernelpanicsoft.archie.config.serializer.Json5ConfigSerializer
import net.kernelpanicsoft.archie.config.serializer.TomlConfigSerializer
import net.kernelpanicsoft.archie.APlatform
import net.kernelpanicsoft.archie.util.onClient
import dev.architectury.utils.GameInstance
import dev.architectury.platform.Mod
import dev.architectury.platform.Platform
import kotlinx.serialization.KSerializer
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.descriptors.buildClassSerialDescriptor
import kotlinx.serialization.encoding.*
import net.kernelpanicsoft.archie.config.ConfigSpec.Server.Companion.CONFIG_DIR
import net.kernelpanicsoft.archie.gui.util.KColor
import net.kernelpanicsoft.archie.networking.NetworkChannel
import net.kernelpanicsoft.archie.serialization.SerializationManager
import net.kernelpanicsoft.archie.util.foldEnv
import net.kernelpanicsoft.archie.util.isClient
import net.kernelpanicsoft.archie.util.minecraftServer
import net.kernelpanicsoft.archie.util.rem
import net.kernelpanicsoft.archie.util.sendSystemMessage
import net.minecraft.network.chat.Component
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.level.storage.LevelResource
import java.nio.file.Files
import java.nio.file.Path
import java.util.function.Predicate
import kotlin.reflect.KClass
import kotlin.reflect.full.isSubclassOf

/**
 * A config file. Extend [Common], [Client], [Server] or [Startup] with an `object` nested in a
 * [ConfigContainer]. Which one you choose decides when it loads and whether it's synced. The
 * [CategorySpec]s nested inside are found automatically:
 * ```kotlin
 * object Config : ConfigContainer(MyMod.MOD) {
 *     object Common : ConfigSpec.Common(MyMod.MOD) {
 *         object General : CategorySpec(Component.literal("General")) {
 *             val maxItems by int(Component.literal("Max Items"), default = 64)
 *         }
 *     }
 * }
 * ```
 *
 * @param mod the mod the config belongs to
 * @param title the title of the config screen
 * @param id the name used for the file and the network channel
 */
@Suppress("unused")
sealed class ConfigSpec(val type: Type, val mod: Mod, override val title: Component, override val id: String = title.string.toSnakeCase()) : ConfigNode
{
	internal val channel = NetworkChannel(mod % id)
	/** Builds the config screen. */
	internal val client by lazy { ClientConfigSpec(this) }

	open val synchronized = false

	/** Top-level sections of this config. */
	val categories: List<CategorySpec>
		get() = this::class.nestedClasses
			.filterIsInstance<KClass<out CategorySpec>>()
			.filter { it.isSubclassOf(CategorySpec::class) }
			.mapNotNull { klass -> klass.objectInstance }

	/** [categories] indexed by [DataSpec.id]. */
	internal val categoriesMap: Map<String, CategorySpec> by lazy {
		categories.associateBy { it.id }
	}

	/** Reads and writes the file. JSON5 on Fabric and TOML on NeoForge, unless you override it. */
	protected open val fileSerializer: IConfigSerializer = when (val platform = APlatform.platform)
	{
		"fabric" -> Json5ConfigSerializer
		"neoforge" -> TomlConfigSerializer
		else -> throw UnsupportedOperationException("Unsupported platform: $platform")
	}

	/**
	 * The ids of the groups this config is in. Empty for entries of a [ConfigSpecCollection], which get their
	 * folder directly.
	 */
	internal var pathSegments: List<String> = emptyList()

	/**
	 * Whether the file name starts with the mod id and [pathSegments]. `false` for entries of a
	 * [ConfigSpecCollection].
	 */
	internal var filenamePrefixed: Boolean = true

	/**
	 * Whether this is an entry of a [ConfigSpecCollection]. Those are synced over the collection's channel,
	 * because an entry can be created after players have joined, when it's too late to add one.
	 */
	internal var partOfCollection: Boolean = false

	/**
	 * Sends an entry's edits over its collection's channel. `null` if this isn't an entry of a synchronized
	 * collection.
	 */
	internal var collectionSync: (() -> Unit)? = null

	/** Path of the config file, relative to [configFolder], without extension. */
	open val filename: String
		get() = if (filenamePrefixed) (listOf(mod.modId) + pathSegments + id).joinToString("/") else id

	/** Whether [load] has run at least once, or (for a synced spec) a value has been received from the server. */
	var isLoaded: Boolean = false
		internal set

	/**
	 * Whether the values came from a server instead of the local file. If so, they're discarded when the
	 * client disconnects.
	 */
	private var loadedFromSync: Boolean = false

	var configFolder: Path = Platform.getConfigFolder()
		internal set

	private var isEventsRegistered: Boolean = false

	abstract val predicate: () -> Boolean

	/**
	 * Sets up the categories, and syncing if the config is [synchronized]. The file is loaded later, at the
	 * time given by the subclass. Called by [ConfigContainer.init], so don't call it yourself.
	 */
	open fun init()
	{
		SerializationManager {
			module {
				contextual(this@ConfigSpec::class) {
					serializer
				}
			}
		}
		categoriesMap.values.forEach { cat ->
			cat.init()
			cat.registerSpecCollectionNetworking(this)
			cat.wireAccessPredicate(this)
		}
		if (synchronized && !isEventsRegistered && !partOfCollection)
		{
			registerSync()
			channel.register()
			foldEnv(
				client = {
					ClientPlayerEvent.CLIENT_PLAYER_QUIT.register {
						if (this.loadedFromSync)
						{
							this.loadedFromSync = false
							this.isLoaded = false
						}
					}
				},
				server = {
					PlayerEvent.PLAYER_JOIN.register { player ->
						if (!player.server.isSingleplayer)
							channel.toPlayer(player, this)

					}
				}
			)
		}
		isEventsRegistered = true
	}


	/**
	 * Loads the file, creating it if needed, and then the [ConfigSpecCollection]s declared as fields. Those
	 * can't be loaded earlier because a [Server] config only gets its folder just before this.
	 */
	fun load() = fileSerializer.load(this, configFolder).also {
		isLoaded = true
		loadedFromSync = false
		categoriesMap.values.forEach { cat -> cat.attachSpecCollections(this) }
	}

	/** Writes the current values of every field in [categories] to the config file via [fileSerializer]. */
	fun save() = fileSerializer.save(this, configFolder)

	/** Deletes this spec's file. Used by [ConfigSpecCollection.remove] on one of its entries. */
	internal fun deleteFile()
	{
		Files.deleteIfExists(fileSerializer.configPath(this, configFolder))
		isLoaded = false
	}

	/**
	 * Registers the packets that sync this config. An edit from a client is only applied if the player has
	 * permission. Otherwise they get a message and the current values. Clients accept anything the server sends.
	 */
	@Suppress("UNCHECKED_CAST")
	private fun registerSync()
	{
		val klass = this::class as KClass<ConfigSpec>
		channel.serverboundLazy(klass, serializer) { decode, ctx ->
			val player = ctx.player
			if (player.hasPermissions(3))
			{
				decode()
				save()
				channel.toAllPlayers(this)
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
				channel.toPlayer(player as ServerPlayer, this)
			}
		}
		channel.clientbound(klass, serializer) { config, _ ->
			config.isLoaded = true
			config.loadedFromSync = minecraftServer == null
			config.save()
		}
	}

	/** Reads and writes a [ConfigSpec], one category at a time. */
	internal class ConfigSerializer(val factory: () -> ConfigSpec) : KSerializer<ConfigSpec>
	{
		override val descriptor: SerialDescriptor by lazy {
			with(factory())
			{
				buildClassSerialDescriptor(title.string)
				{
					categoriesMap.forEach { (key, value) ->
						element(key, value.serializer.descriptor)
					}
				}
			}
		}

		override fun deserialize(decoder: Decoder): ConfigSpec
		{
			return decoder.decodeStructure(descriptor)
			{
				val spec = factory()
				with(spec)
				{
					while (true)
					{
						when (val index = decodeElementIndex(descriptor))
						{
							in categoriesMap.entries.indices ->
							{
								val (_, value) = categoriesMap.entries.toList()[index]
								decodeSerializableElement(descriptor, index, value.serializer)
							}

							CompositeDecoder.DECODE_DONE -> break
							else -> error("Unexpected index: $index")
						}
					}
				}
				spec
			}
		}

		override fun serialize(encoder: Encoder, value: ConfigSpec)
		{
			encoder.encodeStructure(descriptor)
			{
				value.categoriesMap.entries.forEachIndexed { index, (_, value) ->
					encodeSerializableElement(descriptor, index, value.serializer, value)
				}
			}
		}
	}

	enum class Type
	{
		COMMON,
		CLIENT,
		SERVER,
		STARTUP
	}

	abstract class Common(mod: Mod, title: Component = Component.literal("Common"), id: String = title.string.toSnakeCase()) : ConfigSpec(
		Type.COMMON,
		mod,
		title,
		id,
	)
	{
		private var isEventsRegistered: Boolean = false

		override fun init()
		{
			super.init()
			if (!isEventsRegistered)
			{
				LifecycleEvent.SETUP.register {
					load()
				}
			}
			isEventsRegistered = true
		}

		override val predicate: () -> Boolean = { isLoaded }
	}

	abstract class Client(mod: Mod, title: Component = Component.literal("Client"), id: String = title.string.toSnakeCase()) : ConfigSpec(
		Type.CLIENT,
		mod,
		title,
		id,
	)
	{
		private var isEventsRegistered: Boolean = false

		override fun init()
		{
			super.init()
			if (!isEventsRegistered)
			{
				onClient {
					ClientLifecycleEvent.CLIENT_SETUP.register {
						load()
					}
				}
			}
			isEventsRegistered = true
		}

		override val predicate: () -> Boolean = { isLoaded && isClient }
	}

	abstract class Server(mod: Mod, title: Component = Component.literal("Server"), id: String = title.string.toSnakeCase()) : ConfigSpec(
		Type.SERVER,
		mod,
		title,
		id,
	) {
		private var isEventsRegistered: Boolean = false

		override val synchronized: Boolean = true

		override fun init()
		{
			super.init()
			if (!isEventsRegistered)
			{
				LifecycleEvent.SERVER_BEFORE_START.register { server ->
					configFolder = server.getWorldPath(CONFIG_DIR)
					load()
				}
			}
			isEventsRegistered = true
		}

		override val predicate: () -> Boolean = { isLoaded }

		companion object
		{
			internal val CONFIG_DIR = LevelResource("serverconfig")
		}
	}

	abstract class Startup(mod: Mod, title: Component = Component.literal("Startup"), id: String = title.string.toSnakeCase()) : ConfigSpec(
		Type.STARTUP,
		mod,
		title,
		id,
	)
	{
		override fun init()
		{
			super.init()
			load()
		}

		override val predicate: () -> Boolean = { isLoaded }
	}

	/** [KSerializer] for this spec, used by [fileSerializer] to read/write the config file. */
	internal val serializer by lazy { ConfigSerializer { this } }
}