package net.kernelpanicsoft.archie.config

import io.github.xn32.json5k.SerialComment
import kotlinx.serialization.KSerializer
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.descriptors.buildClassSerialDescriptor
import kotlinx.serialization.encoding.*
import net.kernelpanicsoft.archie.gui.util.KColor
import net.kernelpanicsoft.archie.gui.util.KGradient
import net.kernelpanicsoft.archie.serialization.SerializationManager
import net.kernelpanicsoft.archie.util.isClothConfigLoaded
import net.kernelpanicsoft.archie.util.onClient
import net.minecraft.core.Registry
import net.minecraft.network.chat.Component
import net.minecraft.resources.ResourceLocation
import net.peanuuutz.tomlkt.TomlComment
import kotlin.properties.PropertyDelegateProvider
import kotlin.properties.ReadOnlyProperty
import kotlin.properties.ReadWriteProperty
import kotlin.reflect.KClass
import kotlin.reflect.KProperty

/**
 * Converts this [KColor] to Cloth Config's own [me.shedaniel.math.Color], for handing off to
 * [ClientDataSpec]'s Cloth Config UI widget builders (which need the real type, since it's what
 * Cloth Config's own `ConfigEntryBuilder` methods accept) - top-level and `internal`, rather than
 * a private member of [DataSpec], so [ClientDataSpec] can use it for the same conversion too.
 * Only ever called from inside an [isClothConfigLoaded] check (see [DataSpec.color]/[DataSpec.colorList]/
 * [DataSpec.colorMap]), so this - and the [me.shedaniel.math.Color] reference itself - never
 * actually executes, and therefore never touches Cloth Config's own types, on a client that
 * doesn't have it installed.
 */
internal fun KColor.toClothColor(alpha: Boolean): me.shedaniel.math.Color =
	if (alpha) me.shedaniel.math.Color.ofTransparent(argb) else me.shedaniel.math.Color.ofOpaque(rgb)

/**
 * A group of config fields, declared by subclassing this and adding fields with the
 * `by boolean(...)`, `by int(...)`, etc. delegates below.
 *
 * Each delegate call registers a field under an id derived from the *property* name
 * (snake_cased), stores the field's [FieldType] and default value, and - on the client - mirrors
 * the field into [ClientDataSpec] so Cloth Config can render it. The delegate itself just
 * reads the current value back out of this category's backing maps, so config values are read
 * with plain property access (e.g. `MyConfig.General.enableFeature`).
 *
 * [CategorySpec] is a [DataSpec] subclass used for a [ConfigSpec]'s top-level sections (and
 * supports nested [CategorySpec.subcategories] for grouping in the UI). Subclass [DataSpec]
 * directly instead for non-category values embedded as fields via `spec`/`specList`/`specMap`.
 *
 * @param title Display title shown in the Cloth Config UI.
 * @param id Stable identifier used as this category's key in its parent and in the serialized
 * file. Defaults to the snake_cased [title].
 */
@Suppress("unused")
abstract class DataSpec(val title: Component, val id: String = title.string.toSnakeCase())
{
	/** Client-side mirror of this category, used to build the Cloth Config UI. */
	val client by lazy { ClientDataSpec(this) }

	internal val types: MutableMap<String, FieldType<*>> = linkedMapOf()
	internal val comments: MutableMap<String, String> = mutableMapOf()
	/** The comments as declared, resolved to text only when the file is written ([commentText]). */
	internal val commentComponents: MutableMap<String, Component> = mutableMapOf()
	internal val booleans: MutableMap<String, Boolean> = mutableMapOf()
	internal val ints: MutableMap<String, Int> = mutableMapOf()
	internal val longs: MutableMap<String, Long> = mutableMapOf()
	internal val floats: MutableMap<String, Float> = mutableMapOf()
	internal val doubles: MutableMap<String, Double> = mutableMapOf()
	internal val strings: MutableMap<String, String> = mutableMapOf()
	internal val specs: MutableMap<String, DataSpec> = mutableMapOf()
	internal val registries: MutableMap<String, ResourceLocation> = mutableMapOf()
	internal val keycodes: MutableMap<String, CommonKeyCode> = mutableMapOf()
	internal val colors: MutableMap<String, KColor> = mutableMapOf()
	internal val enums: MutableMap<String, Enum<*>> = mutableMapOf()
	internal val selectors: MutableMap<String, Any> = mutableMapOf()
	internal val configRefs: MutableMap<String, String> = mutableMapOf()
	internal val intLists: MutableMap<String, List<Int>> = mutableMapOf()
	internal val longLists: MutableMap<String, List<Long>> = mutableMapOf()
	internal val floatLists: MutableMap<String, List<Float>> = mutableMapOf()
	internal val doubleLists: MutableMap<String, List<Double>> = mutableMapOf()
	internal val stringLists: MutableMap<String, List<String>> = mutableMapOf()
	internal val specLists: MutableMap<String, List<DataSpec>> = mutableMapOf()
	internal val registryLists: MutableMap<String, List<ResourceLocation>> = mutableMapOf()
	internal val keycodeLists: MutableMap<String, List<CommonKeyCode>> = mutableMapOf()
	internal val colorLists: MutableMap<String, List<KColor>> = mutableMapOf()
	internal val gradients: MutableMap<String, KGradient> = mutableMapOf()
	internal val intMaps: MutableMap<String, Map<String, Int>> = mutableMapOf()
	internal val longMaps: MutableMap<String, Map<String, Long>> = mutableMapOf()
	internal val floatMaps: MutableMap<String, Map<String, Float>> = mutableMapOf()
	internal val doubleMaps: MutableMap<String, Map<String, Double>> = mutableMapOf()
	internal val stringMaps: MutableMap<String, Map<String, String>> = mutableMapOf()
	internal val specMaps: MutableMap<String, Map<String, DataSpec>> = mutableMapOf()
	internal val registryMaps: MutableMap<String, Map<String, ResourceLocation>> = mutableMapOf()
	internal val keycodeMaps: MutableMap<String, Map<String, CommonKeyCode>> = mutableMapOf()
	internal val colorMaps: MutableMap<String, Map<String, KColor>> = mutableMapOf()

	/**
	 * [ConfigSpecList]/[ConfigSpecMap] fields declared via [configSpecList]/[configSpecMap] - kept
	 * separate from [types] since each is backed by its own directory of files, not a value
	 * serialized inline into this spec's own file. Attached (given a [ConfigSpecCollection.baseFolder]
	 * and scanned) by the owning [ConfigSpec] during its own [ConfigSpec.init].
	 */
	internal val specCollections: MutableMap<String, ConfigSpecCollection<*>> = linkedMapOf()

	/**
	 * Whether this category is currently active. When `false`, Cloth Config hides/disables the
	 * category's fields in the UI. Override with a `get()` that reads another field (e.g. a
	 * parent toggle) to make this category conditional.
	 */
	open val isEnabled: Boolean = true

	/** Registers [CategorySpec.subcategories] as fields on this category, recursively. */
	internal open fun init()
	{
		SerializationManager {
			module {
				contextual(this@DataSpec::class) {
					serializer
				}
			}
		}
	}

	/**
	 * Gates every field declared on this [DataSpec] (and, once wired, its [CategorySpec.subcategories]
	 * and nested `spec`/`specList`/`specMap` values) - denies access until wired, by
	 * [ConfigSpec.init], to the owning [ConfigSpec.predicate]. Reading/writing a field while this
	 * returns `false` throws (e.g. a [ConfigSpec.Client]'s fields on a dedicated server, or any
	 * field before its config has loaded) rather than silently returning a stale default.
	 */
	internal var accessPredicate: () -> Boolean = { false }

	/** Wraps a field delegate so every read/write checks [accessPredicate] first. See the field-declaring functions below. */
	private fun <T> ReadWriteProperty<DataSpec, T>.gated(): ReadWriteProperty<DataSpec, T> = object : ReadWriteProperty<DataSpec, T>
	{
		override fun getValue(thisRef: DataSpec, property: KProperty<*>): T
		{
			check(thisRef.accessPredicate()) { "Cannot read '${property.name}' on '${thisRef.title.string}' - not available on this side, or not loaded yet" }
			return this@gated.getValue(thisRef, property)
		}

		override fun setValue(thisRef: DataSpec, property: KProperty<*>, value: T)
		{
			check(thisRef.accessPredicate()) { "Cannot write '${property.name}' on '${thisRef.title.string}' - not available on this side, or not loaded yet" }
			this@gated.setValue(thisRef, property, value)
		}
	}

	/** [gated], for a read-only field ([configSpecList]/[configSpecMap]). */
	private fun <T> ReadOnlyProperty<DataSpec, T>.gatedReadOnly(): ReadOnlyProperty<DataSpec, T> = ReadOnlyProperty { thisRef, property ->
		check(thisRef.accessPredicate()) { "Cannot read '${property.name}' on '${thisRef.title.string}' - not available on this side, or not loaded yet" }
		this@gatedReadOnly.getValue(thisRef, property)
	}

	/**
	 * Declares a `Boolean` config field, e.g. `val/var enableFeature by boolean(...)`.
	 *
	 * The field's id is the delegated property's name, snake_cased. On the client, the field is
	 * also registered with [ClientDataSpec] so it renders as a toggle in the Cloth Config UI.
	 * Writing back to this delegate will update the current value, and reading from it will
	 * return the current value. To persist changes, you must call [ConfigSpec.save] or the value will not be saved to disk.
	 *
	 * @param title Display title shown in the Cloth Config UI.
	 * @param comment Optional comment written next to the field in the serialized file (JSON5/TOML)
	 * and used as the UI tooltip.
	 * @param default Value used until a stored/loaded value overrides it.
	 * @param resetKey Optional label for the UI's "reset to default" control.
	 * @return A read/write property delegate exposing the field's current value.
	 */
	protected fun boolean(
		title: Component,
		comment: Component? = null,
		default: Boolean = false,
		resetKey: Component? = null,
		needsRestart: Boolean = false
	): PropertyDelegateProvider<DataSpec, ReadWriteProperty<DataSpec, Boolean>> =
		PropertyDelegateProvider { _, property ->
			val id = property.name.toSnakeCase()
			if (comment != null)
			{
				commentComponents[id] = comment; comments[id] = comment.string
			}
			onClient {
				client.boolean(id, title, comment, default, resetKey)
			}
			types[id] = FieldType.Boolean
			booleans.putIfAbsent(id, default)
			val delegate = object : ReadWriteProperty<DataSpec, Boolean>
			{
				override fun getValue(
					thisRef: DataSpec,
					property: KProperty<*>
				): Boolean = booleans.getOrPut(id) { default }

				override fun setValue(
					thisRef: DataSpec,
					property: KProperty<*>,
					value: Boolean
				) { booleans[id] = value }
			}
			delegate.gated()
		}

	/** Declares an `Int` config field. See [boolean] for parameter semantics. */
	protected fun int(
		title: Component,
		comment: Component? = null,
		default: Int = 0,
		resetKey: Component? = null,
		needsRestart: Boolean = false
	): PropertyDelegateProvider<DataSpec, ReadWriteProperty<DataSpec, Int>> =
		PropertyDelegateProvider { _, property ->
			val id = property.name.toSnakeCase()
			if (comment != null)
			{
				commentComponents[id] = comment; comments[id] = comment.string
			}
			onClient {
				client.int(id, title, comment, default, resetKey)
			}
			types[id] = FieldType.Int
			ints.putIfAbsent(id, default)
			val delegate = object : ReadWriteProperty<DataSpec, Int>
			{
				override fun getValue(
					thisRef: DataSpec,
					property: KProperty<*>
				): Int = ints.getOrPut(id) { default }

				override fun setValue(
					thisRef: DataSpec,
					property: KProperty<*>,
					value: Int
				) { ints[id] = value }
			}
			delegate.gated()
		}

	/** Declares a `Long` config field. See [boolean] for parameter semantics. */
	protected fun long(
		title: Component,
		comment: Component? = null,
		default: Long = 0,
		resetKey: Component? = null,
		needsRestart: Boolean = false
	): PropertyDelegateProvider<DataSpec, ReadWriteProperty<DataSpec, Long>> =
		PropertyDelegateProvider { _, property ->
			val id = property.name.toSnakeCase()
			if (comment != null)
			{
				commentComponents[id] = comment; comments[id] = comment.string
			}
			onClient {
				client.long(id, title, comment, default, resetKey)
			}
			types[id] = FieldType.Long
			longs.putIfAbsent(id, default)
			val delegate = object : ReadWriteProperty<DataSpec, Long>
			{
				override fun getValue(
					thisRef: DataSpec,
					property: KProperty<*>
				): Long = longs.getOrPut(id) { default }

				override fun setValue(
					thisRef: DataSpec,
					property: KProperty<*>,
					value: Long
				) { longs[id] = value }
			}
			delegate.gated()
		}

	/**
	 * Declares an `Int` config field rendered as a slider bounded by [min]/[max]. See [boolean]
	 * for the remaining parameter semantics.
	 *
	 * @param min Minimum value the slider allows.
	 * @param max Maximum value the slider allows.
	 * @param default Defaults to the midpoint of [min] and [max] if not given.
	 */
	protected fun intSlider(
		title: Component,
		comment: Component? = null,
		min: Int,
		max: Int,
		default: Int = min + (max - min) / 2,
		resetKey: Component? = null,
		needsRestart: Boolean = false
	): PropertyDelegateProvider<DataSpec, ReadWriteProperty<DataSpec, Int>> =
		PropertyDelegateProvider { _, property ->
			val id = property.name.toSnakeCase()
			if (comment != null)
			{
				commentComponents[id] = comment; comments[id] = comment.string
			}
			onClient {
				client.intSlider(id, title, comment, min, max, default, resetKey)
			}
			types[id] = FieldType.Int
			ints.putIfAbsent(id, default)
			val delegate = object : ReadWriteProperty<DataSpec, Int>
			{
				override fun getValue(
					thisRef: DataSpec,
					property: KProperty<*>
				): Int = ints.getOrPut(id) { default }

				override fun setValue(
					thisRef: DataSpec,
					property: KProperty<*>,
					value: Int
				) { ints[id] = value }
			}
			delegate.gated()
		}

	/** Declares a `Long` config field rendered as a slider. See [intSlider] for parameter semantics. */
	protected fun longSlider(
		title: Component,
		comment: Component? = null,
		min: Long,
		max: Long,
		default: Long = min + (max - min) / 2,
		resetKey: Component? = null,
		needsRestart: Boolean = false
	): PropertyDelegateProvider<DataSpec, ReadWriteProperty<DataSpec, Long>> =
		PropertyDelegateProvider { _, property ->
			val id = property.name.toSnakeCase()
			if (comment != null)
			{
				commentComponents[id] = comment; comments[id] = comment.string
			}
			onClient {
				client.longSlider(id, title, comment, min, max, default, resetKey)
			}
			types[id] = FieldType.Long
			longs.putIfAbsent(id, default)
			val delegate = object : ReadWriteProperty<DataSpec, Long>
			{
				override fun getValue(
					thisRef: DataSpec,
					property: KProperty<*>
				): Long = longs.getOrPut(id) { default }

				override fun setValue(
					thisRef: DataSpec,
					property: KProperty<*>,
					value: Long
				) { longs[id] = value }
			}
			delegate.gated()
		}

	/** Declares a `Float` config field. See [boolean] for parameter semantics. */
	protected fun float(
		title: Component,
		comment: Component? = null,
		default: Float = 0.0f,
		resetKey: Component? = null,
		needsRestart: Boolean = false
	): PropertyDelegateProvider<DataSpec, ReadWriteProperty<DataSpec, Float>> =
		PropertyDelegateProvider { _, property ->
			val id = property.name.toSnakeCase()
			if (comment != null)
			{
				commentComponents[id] = comment; comments[id] = comment.string
			}
			onClient {
				client.float(id, title, comment, default, resetKey)
			}
			types[id] = FieldType.Float
			floats.putIfAbsent(id, default)
			val delegate = object : ReadWriteProperty<DataSpec, Float>
			{
				override fun getValue(
					thisRef: DataSpec,
					property: KProperty<*>
				): Float = floats.getOrPut(id) { default }

				override fun setValue(
					thisRef: DataSpec,
					property: KProperty<*>,
					value: Float
				) { floats[id] = value }
			}
			delegate.gated()
		}

	/** Declares a `Double` config field. See [boolean] for parameter semantics. */
	protected fun double(
		title: Component,
		comment: Component? = null,
		default: Double = 0.0,
		resetKey: Component? = null,
		needsRestart: Boolean = false
	): PropertyDelegateProvider<DataSpec, ReadWriteProperty<DataSpec, Double>> =
		PropertyDelegateProvider { _, property ->
			val id = property.name.toSnakeCase()
			if (comment != null)
			{
				commentComponents[id] = comment; comments[id] = comment.string
			}
			onClient {
				client.double(id, title, comment, default, resetKey)
			}
			types[id] = FieldType.Double
			doubles.putIfAbsent(id, default)
			val delegate = object : ReadWriteProperty<DataSpec, Double>
			{
				override fun getValue(
					thisRef: DataSpec,
					property: KProperty<*>
				): Double = doubles.getOrPut(id) { default }

				override fun setValue(
					thisRef: DataSpec,
					property: KProperty<*>,
					value: Double
				) { doubles[id] = value }
			}
			delegate.gated()
		}

	/** Declares a `String` config field. See [boolean] for parameter semantics. */
	protected fun string(
		title: Component,
		comment: Component? = null,
		default: String = "",
		resetKey: Component? = null,
		needsRestart: Boolean = false
	): PropertyDelegateProvider<DataSpec, ReadWriteProperty<DataSpec, String>> =
		PropertyDelegateProvider { _, property ->
			val id = property.name.toSnakeCase()
			if (comment != null)
			{
				commentComponents[id] = comment; comments[id] = comment.string
			}
			onClient {
				client.string(id, title, comment, default, resetKey)
			}
			types[id] = FieldType.String
			strings.putIfAbsent(id, default)
			val delegate = object : ReadWriteProperty<DataSpec, String>
			{
				override fun getValue(
					thisRef: DataSpec,
					property: KProperty<*>
				): String = strings.getOrPut(id) { default }

				override fun setValue(
					thisRef: DataSpec,
					property: KProperty<*>,
					value: String
				) { strings[id] = value }
			}
			delegate.gated()
		}

	/**
	 * Declares a field that embeds another [DataSpec] as a nested, serializable section. See
	 * [boolean] for the remaining parameter semantics.
	 *
	 * @param default Instance used until a stored/loaded value overrides it. Never mutated in
	 * place - deserialization always builds a fresh instance via [factory].
	 * @param factory Creates a new instance of the nested spec; used by the deserializer so
	 * loading a saved value never mutates [default].
	 */
	@Suppress("UNCHECKED_CAST")
	protected fun <T : DataSpec> spec(
		title: Component,
		comment: Component? = null,
		default: T,
		factory: () -> T,
		resetKey: Component? = null,
		needsRestart: Boolean = false
	): PropertyDelegateProvider<DataSpec, ReadWriteProperty<DataSpec, T>> =
		PropertyDelegateProvider { _, property ->
			val id = property.name.toSnakeCase()
			if (comment != null)
			{
				commentComponents[id] = comment; comments[id] = comment.string
			}
			onClient {
				client.spec(id, title, comment, default, resetKey)
			}
			types[id] = FieldType.Spec { factory() } as FieldType<T>
			(specs as MutableMap<String, T>).putIfAbsent(id, default)
			val delegate = object : ReadWriteProperty<DataSpec, T>
			{
				override fun getValue(
					thisRef: DataSpec,
					property: KProperty<*>
				): T = (specs as MutableMap<String, T>).getOrPut(id) { default }

				override fun setValue(
					thisRef: DataSpec,
					property: KProperty<*>,
					value: T
				) { specs[id] = value }
			}
			delegate.gated()
		}

	/**
	 * Declares a directory-backed, runtime-managed list of [ConfigSpec] files as a field, rendered
	 * as a native Cloth Config add/remove list - see [ConfigSpecList]. Unlike other fields, the
	 * exposed value is the [ConfigSpecList] itself (so callers can use [ConfigSpecList.add]/
	 * [ConfigSpecList.remove]/[ConfigSpecList.entries]), not a plain `List<T>`, and it isn't part
	 * of this spec's own serialized file - it's populated once the owning config initializes.
	 *
	 * @param directory Subfolder (next to the owning config's own file) this field's entries live
	 * in. Defaults to the property's own id.
	 * @param synchronized See [ConfigSpecCollection.synchronized] - only meaningful when the
	 * owning [ConfigSpec] is itself a [ConfigSpec.Server].
	 * @param factory Builds a new/loading entry for the given entry id (its filename).
	 */
	protected fun <T : ConfigSpec> configSpecList(
		title: Component,
		directory: String? = null,
		synchronized: Boolean = false,
		factory: (entryId: String) -> T,
	): PropertyDelegateProvider<DataSpec, ReadOnlyProperty<DataSpec, ConfigSpecList<T>>> =
		PropertyDelegateProvider { _, property ->
			val id = property.name.toSnakeCase()
			val collection = ConfigSpecList(title, id, directory ?: id, synchronized, factory)
			specCollections[id] = collection
			onClient { client.configSpecCollection(collection) }
			ReadOnlyProperty<DataSpec, ConfigSpecList<T>> { _, _ -> collection }.gatedReadOnly()
		}

	/** Declares a directory-backed, runtime-managed map of [ConfigSpec] files as a field. See [configSpecList] for the remaining semantics. */
	protected fun <T : ConfigSpec> configSpecMap(
		title: Component,
		directory: String? = null,
		synchronized: Boolean = false,
		factory: (entryId: String) -> T,
	): PropertyDelegateProvider<DataSpec, ReadOnlyProperty<DataSpec, ConfigSpecMap<T>>> =
		PropertyDelegateProvider { _, property ->
			val id = property.name.toSnakeCase()
			val collection = ConfigSpecMap(title, id, directory ?: id, synchronized, factory)
			specCollections[id] = collection
			onClient { client.configSpecCollection(collection) }
			ReadOnlyProperty<DataSpec, ConfigSpecMap<T>> { _, _ -> collection }.gatedReadOnly()
		}

	/**
	 * Declares a field that references one of a fixed set of statically-declared [options] -
	 * a [ConfigSpec], not a plain value - stored as that option's [ConfigSpec.id] rather than a
	 * copy of its data. The UI renders it like [selector] (cycles through [options] by title) plus
	 * an "Edit" button (like [ConfigSpecEntry][net.kernelpanicsoft.archie.config.entry.ConfigSpecEntry])
	 * opening the currently-selected option's own screen. See [boolean] for the remaining parameter
	 * semantics.
	 *
	 * @param options The fixed set of configs this field can point at.
	 * @param default Used until a stored value overrides it, and as the fallback if a stored id no
	 * longer matches any of [options] (e.g. one was removed by a mod update).
	 */
	protected fun <T : ConfigSpec> configRef(
		title: Component,
		comment: Component? = null,
		options: List<T>,
		default: T,
		resetKey: Component? = null,
		needsRestart: Boolean = false,
	): PropertyDelegateProvider<DataSpec, ReadWriteProperty<DataSpec, T>> =
		PropertyDelegateProvider { _, property ->
			val id = property.name.toSnakeCase()
			if (comment != null)
			{
				commentComponents[id] = comment; comments[id] = comment.string
			}
			onClient {
				client.configRef(id, title, comment, options, default, resetKey)
			}
			types[id] = FieldType.ConfigRef(options, default)
			configRefs.putIfAbsent(id, default.id)
			val delegate = object : ReadWriteProperty<DataSpec, T>
			{
				override fun getValue(
					thisRef: DataSpec,
					property: KProperty<*>
				): T
				{
					val currentId = configRefs.getOrPut(id) { default.id }
					return options.find { it.id == currentId } ?: default
				}

				override fun setValue(
					thisRef: DataSpec,
					property: KProperty<*>,
					value: T
				) { configRefs[id] = value.id }
			}
			delegate.gated()
		}

	/**
	 * Declares a field whose value is an entry of a vanilla [Registry], stored as the entry's
	 * [ResourceLocation] key. See [boolean] for the remaining parameter semantics.
	 *
	 * @param registry Registry the field's value is looked up in.
	 * @param subclass If given, narrows the entries offered in the UI to this runtime type; the
	 * stored key is still resolved against the full [registry].
	 */
	protected fun <T : Any, R : T> registry(
		title: Component,
		comment: Component? = null,
		default: T,
		registry: Registry<T>,
		resetKey: Component? = null,
		subclass: KClass<R>? = null,
		needsRestart: Boolean = false
	): PropertyDelegateProvider<DataSpec, ReadWriteProperty<DataSpec, R>> =
		PropertyDelegateProvider { _, property ->
			val id = property.name.toSnakeCase()
			if (comment != null)
			{
				commentComponents[id] = comment; comments[id] = comment.string
			}
			onClient {
				client.registry(id, title, comment, default, registry, resetKey, subclass)
			}
			types[id] = FieldType.Registry
			registries.putIfAbsent(id, registry.getKey(default)!!)
			val delegate = object : ReadWriteProperty<DataSpec, R>
			{
				@Suppress("UNCHECKED_CAST")
				override fun getValue(
					thisRef: DataSpec,
					property: KProperty<*>
				): R = (registry.get(registries.getOrPut(id) {
					registry.getKey(default)!!
				}) ?: default) as R

				override fun setValue(
					thisRef: DataSpec,
					property: KProperty<*>,
					value: R
				) { registries[id] = registry.getKey(value)!! }
			}
			delegate.gated()
		}

	/**
	 * Declares a [CommonKeyCode] config field, rendered as a keybind picker. See [boolean] for
	 * the remaining parameter semantics.
	 */
	protected fun keycode(
		title: Component,
		comment: Component? = null,
		default: CommonKeyCode = CommonKeyCode.unknown,
		resetKey: Component? = null,
		needsRestart: Boolean = false
	): PropertyDelegateProvider<DataSpec, ReadWriteProperty<DataSpec, CommonKeyCode>> =
		PropertyDelegateProvider { _, property ->
			val id = property.name.toSnakeCase()
			if (comment != null)
			{
				commentComponents[id] = comment; comments[id] = comment.string
			}
			onClient {
				client.keycode(id, title, comment, default, resetKey)
			}
			types[id] = FieldType.KeyCode
			keycodes.putIfAbsent(id, default)
			val delegate = object : ReadWriteProperty<DataSpec, CommonKeyCode>
			{
				override fun getValue(
					thisRef: DataSpec,
					property: KProperty<*>
				): CommonKeyCode = keycodes.getOrPut(id) { default }

				override fun setValue(
					thisRef: DataSpec,
					property: KProperty<*>,
					value: CommonKeyCode
				) { keycodes[id] = value }
			}
			delegate.gated()
		}

	/**
	 * Declares a [KColor] (ARGB) config field, rendered as a color picker. See [boolean] for the
	 * remaining parameter semantics.
	 *
	 * @param alpha Whether the picker allows editing the alpha channel.
	 */
	protected fun color(
		title: Component,
		comment: Component? = null,
		alpha: Boolean = false,
		default: KColor = KColor.WHITE,
		resetKey: Component? = null,
		needsRestart: Boolean = false
	): PropertyDelegateProvider<DataSpec, ReadWriteProperty<DataSpec, KColor>> =
		PropertyDelegateProvider { _, property ->
			val id = property.name.toSnakeCase()
			if (comment != null)
			{
				commentComponents[id] = comment; comments[id] = comment.string
			}
			onClient {
				if (isClothConfigLoaded)
					client.color(id, title, comment, alpha, default.toClothColor(alpha), resetKey)
			}
			types[id] = FieldType.Color
			colors.putIfAbsent(id, default)
			val delegate = object : ReadWriteProperty<DataSpec, KColor>
			{
				override fun getValue(
					thisRef: DataSpec,
					property: KProperty<*>
				): KColor = colors.getOrPut(id) { default }

				override fun setValue(
					thisRef: DataSpec,
					property: KProperty<*>,
					value: KColor
				) { colors[id] = value }
			}
			delegate.gated()
		}

	/**
	 * Declares a field whose value is one entry of the enum [kclass], rendered as a cycling
	 * selector over all of the enum's entries. See [boolean] for the remaining parameter
	 * semantics.
	 *
	 * @param kclass The enum type to select from.
	 */
	@Suppress("UNCHECKED_CAST")
	protected fun <T : Enum<T>> enumSelector(
		title: Component,
		comment: Component? = null,
		kclass: KClass<T>,
		default: T,
		resetKey: Component? = null,
		needsRestart: Boolean = false
	): PropertyDelegateProvider<DataSpec, ReadWriteProperty<DataSpec, T>> =
		PropertyDelegateProvider { _, property ->
			val id = property.name.toSnakeCase()
			if (comment != null)
			{
				commentComponents[id] = comment; comments[id] = comment.string
			}
			onClient {
				client.enumSelector(id, title, comment, kclass, default, resetKey)
			}
			types[id] = FieldType.EnumSelector(kclass)
			enums.putIfAbsent(id, default)
			val delegate = object : ReadWriteProperty<DataSpec, T>
			{
				override fun getValue(
					thisRef: DataSpec,
					property: KProperty<*>
				): T = enums.getOrPut(id) { default } as T

				override fun setValue(
					thisRef: DataSpec,
					property: KProperty<*>,
					value: T
				) { enums[id] = value }
			}
			delegate.gated()
		}

	/**
	 * Declares a field whose value is one of an arbitrary fixed set of [entries], rendered as a
	 * cycling selector. Unlike [enumSelector], the value type isn't required to be an `enum
	 * class`. See [boolean] for the remaining parameter semantics.
	 *
	 * @param kclass Runtime type of the selectable values.
	 * @param entries The fixed set of values the selector cycles through.
	 */
	@Suppress("UNCHECKED_CAST")
	protected fun <T : Any> selector(
		title: Component,
		comment: Component? = null,
		kclass: KClass<T>,
		default: T,
		entries: Array<T>,
		resetKey: Component? = null,
		needsRestart: Boolean = false
	): PropertyDelegateProvider<DataSpec, ReadWriteProperty<DataSpec, T>> =
		PropertyDelegateProvider { _, property ->
			val id = property.name.toSnakeCase()
			if (comment != null)
			{
				commentComponents[id] = comment; comments[id] = comment.string
			}
			onClient {
				client.selector(id, title, comment, kclass, default, entries, resetKey)
			}
			types[id] = FieldType.Selector(kclass)
			selectors.putIfAbsent(id, default)
			val delegate = object : ReadWriteProperty<DataSpec, T>
			{
				override fun getValue(
					thisRef: DataSpec,
					property: KProperty<*>
				): T = selectors.getOrPut(id) { default } as T

				override fun setValue(
					thisRef: DataSpec,
					property: KProperty<*>,
					value: T
				) { selectors[id] = value }
			}
			delegate.gated()
		}

	/** Declares a `List<Int>` config field. See [boolean] for parameter semantics. */
	protected fun intList(
		title: Component,
		comment: Component? = null,
		default: List<Int> = listOf(),
		resetKey: Component? = null,
		needsRestart: Boolean = false
	): PropertyDelegateProvider<DataSpec, ReadWriteProperty<DataSpec, List<Int>>> =
		PropertyDelegateProvider { _, property ->
			val id = property.name.toSnakeCase()
			if (comment != null)
			{
				commentComponents[id] = comment; comments[id] = comment.string
			}
			onClient {
				client.intList(id, title, comment, default, resetKey)
			}
			types[id] = FieldType.IntList
			intLists.putIfAbsent(id, default)
			val delegate = object : ReadWriteProperty<DataSpec, List<Int>>
			{
				override fun getValue(
					thisRef: DataSpec,
					property: KProperty<*>
				): List<Int> = intLists.getOrPut(id) { default }

				override fun setValue(
					thisRef: DataSpec,
					property: KProperty<*>,
					value: List<Int>
				) { intLists[id] = value }
			}
			delegate.gated()
		}

	/** Declares a `List<Long>` config field. See [boolean] for parameter semantics. */
	protected fun longList(
		title: Component,
		comment: Component? = null,
		default: List<Long> = listOf(),
		resetKey: Component? = null,
		needsRestart: Boolean = false
	): PropertyDelegateProvider<DataSpec, ReadWriteProperty<DataSpec, List<Long>>> =
		PropertyDelegateProvider { _, property ->
			val id = property.name.toSnakeCase()
			if (comment != null)
			{
				commentComponents[id] = comment; comments[id] = comment.string
			}
			onClient {
				client.longList(id, title, comment, default, resetKey)
			}
			types[id] = FieldType.LongList
			longLists.putIfAbsent(id, default)
			val delegate = object : ReadWriteProperty<DataSpec, List<Long>>
			{
				override fun getValue(
					thisRef: DataSpec,
					property: KProperty<*>
				): List<Long> = longLists.getOrPut(id) { default }

				override fun setValue(
					thisRef: DataSpec,
					property: KProperty<*>,
					value: List<Long>
				) { longLists[id] = value }
			}
			delegate.gated()
		}

	/** Declares a `List<Float>` config field. See [boolean] for parameter semantics. */
	protected fun floatList(
		title: Component,
		comment: Component? = null,
		default: List<Float> = listOf(),
		resetKey: Component? = null,
		needsRestart: Boolean = false
	): PropertyDelegateProvider<DataSpec, ReadWriteProperty<DataSpec, List<Float>>> =
		PropertyDelegateProvider { _, property ->
			val id = property.name.toSnakeCase()
			if (comment != null)
			{
				commentComponents[id] = comment; comments[id] = comment.string
			}
			onClient {
				client.floatList(id, title, comment, default, resetKey)
			}
			types[id] = FieldType.FloatList
			floatLists.putIfAbsent(id, default)
			val delegate = object : ReadWriteProperty<DataSpec, List<Float>>
			{
				override fun getValue(
					thisRef: DataSpec,
					property: KProperty<*>
				): List<Float> = floatLists.getOrPut(id) { default }

				override fun setValue(
					thisRef: DataSpec,
					property: KProperty<*>,
					value: List<Float>
				) { floatLists[id] = value }
			}
			delegate.gated()
		}

	/** Declares a `List<Double>` config field. See [boolean] for parameter semantics. */
	protected fun doubleList(
		title: Component,
		comment: Component? = null,
		default: List<Double> = listOf(),
		resetKey: Component? = null,
		needsRestart: Boolean = false
	): PropertyDelegateProvider<DataSpec, ReadWriteProperty<DataSpec, List<Double>>> =
		PropertyDelegateProvider { _, property ->
			val id = property.name.toSnakeCase()
			if (comment != null)
			{
				commentComponents[id] = comment; comments[id] = comment.string
			}
			onClient {
				client.doubleList(id, title, comment, default, resetKey)
			}
			types[id] = FieldType.DoubleList
			doubleLists.putIfAbsent(id, default)
			val delegate = object : ReadWriteProperty<DataSpec, List<Double>>
			{
				override fun getValue(
					thisRef: DataSpec,
					property: KProperty<*>
				): List<Double> = doubleLists.getOrPut(id) { default }

				override fun setValue(
					thisRef: DataSpec,
					property: KProperty<*>,
					value: List<Double>
				) { doubleLists[id] = value }
			}
			delegate.gated()
		}

	/** Declares a `List<String>` config field. See [boolean] for parameter semantics. */
	protected fun stringList(
		title: Component,
		comment: Component? = null,
		default: List<String> = listOf(),
		resetKey: Component? = null,
		needsRestart: Boolean = false
	): PropertyDelegateProvider<DataSpec, ReadWriteProperty<DataSpec, List<String>>> =
		PropertyDelegateProvider { _, property ->
			val id = property.name.toSnakeCase()
			if (comment != null)
			{
				commentComponents[id] = comment; comments[id] = comment.string
			}
			onClient {
				client.stringList(id, title, comment, default, resetKey)
			}
			types[id] = FieldType.StringList
			stringLists.putIfAbsent(id, default)
			val delegate = object : ReadWriteProperty<DataSpec, List<String>>
			{
				override fun getValue(
					thisRef: DataSpec,
					property: KProperty<*>
				): List<String> = stringLists.getOrPut(id) { default }

				override fun setValue(
					thisRef: DataSpec,
					property: KProperty<*>,
					value: List<String>
				) { stringLists[id] = value }
			}
			delegate.gated()
		}

	/** Declares a `List` of nested [DataSpec] entries. See [spec] for parameter semantics. */
	@Suppress("UNCHECKED_CAST")
	protected fun <T : DataSpec> specList(
		title: Component,
		comment: Component? = null,
		default: List<T> = listOf(),
		factory: () -> T,
		resetKey: Component? = null,
		needsRestart: Boolean = false
	): PropertyDelegateProvider<DataSpec, ReadWriteProperty<DataSpec, List<T>>> =
		PropertyDelegateProvider { _, property ->
			val id = property.name.toSnakeCase()
			if (comment != null)
			{
				commentComponents[id] = comment; comments[id] = comment.string
			}
			onClient {
				client.specList(id, title, comment, default, factory, resetKey)
			}
			types[id] = FieldType.SpecList(factory) as FieldType<List<T>>
			specLists.putIfAbsent(id, default)
			val delegate = object : ReadWriteProperty<DataSpec, List<T>>
			{
				override fun getValue(
					thisRef: DataSpec,
					property: KProperty<*>
				): List<T> = specLists.getOrPut(id) { default } as List<T>

				override fun setValue(
					thisRef: DataSpec,
					property: KProperty<*>,
					value: List<T>
				) { specLists[id] = value }
			}
			delegate.gated()
		}

	/**
	 * Declares a `List` of [Registry] entries, stored as a list of [ResourceLocation] keys. See
	 * [registry] for parameter semantics.
	 *
	 * @param factory Used to produce a fallback value if a stored key no longer resolves in
	 * [registry] (e.g. the entry was removed by a datapack/mod update).
	 */
	protected fun <T : Any, R : T> registryList(
		title: Component,
		comment: Component? = null,
		default: List<T> = listOf(),
		factory: () -> T,
		registry: Registry<T>,
		resetKey: Component? = null,
		subclass: KClass<R>? = null,
		needsRestart: Boolean = false
	): PropertyDelegateProvider<DataSpec, ReadWriteProperty<DataSpec, List<R>>> =
		PropertyDelegateProvider { _, property ->
			val id = property.name.toSnakeCase()
			if (comment != null)
			{
				commentComponents[id] = comment; comments[id] = comment.string
			}
			onClient {
				client.registryList(id, title, comment, default, factory, registry, resetKey, subclass)
			}
			types[id] = FieldType.RegistryList
			registryLists.putIfAbsent(id, default.map { registry.getKey(it)!! })
			val delegate = object : ReadWriteProperty<DataSpec, List<R>>
			{
				@Suppress("UNCHECKED_CAST")
				override fun getValue(
					thisRef: DataSpec,
					property: KProperty<*>
				): List<R> = registryLists.getOrPut(id) {
					default.map { registry.getKey(it)!! }
				}.map { (registry.get(it) ?: factory()) as R }

				override fun setValue(
					thisRef: DataSpec,
					property: KProperty<*>,
					value: List<R>
				) { registryLists[id] = value.map { registry.getKey(it)!! } }
			}
			delegate.gated()
		}

	/** Declares a `List<CommonKeyCode>` config field. See [keycode] for parameter semantics. */
	protected fun keycodeList(
		title: Component,
		comment: Component? = null,
		default: List<CommonKeyCode> = listOf(),
		factory: () -> CommonKeyCode = CommonKeyCode.Companion::unknown,
		resetKey: Component? = null,
		needsRestart: Boolean = false
	): PropertyDelegateProvider<DataSpec, ReadWriteProperty<DataSpec, List<CommonKeyCode>>> =
		PropertyDelegateProvider { _, property ->
			val id = property.name.toSnakeCase()
			if (comment != null)
			{
				commentComponents[id] = comment; comments[id] = comment.string
			}
			onClient {
				client.keycodeList(id, title, comment, default, factory, resetKey)
			}
			types[id] = FieldType.KeyCodeList
			keycodeLists.putIfAbsent(id, default )
			val delegate = object : ReadWriteProperty<DataSpec, List<CommonKeyCode>>
			{
				override fun getValue(
					thisRef: DataSpec,
					property: KProperty<*>
				): List<CommonKeyCode> = keycodeLists.getOrPut(id) { default }

				override fun setValue(
					thisRef: DataSpec,
					property: KProperty<*>,
					value: List<CommonKeyCode>
				) { keycodeLists[id] = value }
			}
			delegate.gated()
		}

	/**
	 * Declares a [KGradient] config field: colour stops along 0..1, edited on a preview bar of the gradient (click to add
	 * a stop, drag to move one, right-click to remove one, its colour typed in hex). See [color] for the remaining
	 * parameter semantics.
	 */
	protected fun gradient(
		title: Component,
		comment: Component? = null,
		alpha: Boolean = false,
		default: KGradient = KGradient.even(KColor.BLACK, KColor.WHITE),
		resetKey: Component? = null,
		needsRestart: Boolean = false
	): PropertyDelegateProvider<DataSpec, ReadWriteProperty<DataSpec, KGradient>> =
		PropertyDelegateProvider { _, property ->
			val id = property.name.toSnakeCase()
			if (comment != null)
			{
				commentComponents[id] = comment; comments[id] = comment.string
			}
			onClient {
				if (isClothConfigLoaded)
					client.gradient(id, title, comment, alpha, default, resetKey, needsRestart)
			}
			types[id] = FieldType.Gradient
			gradients.putIfAbsent(id, default)
			val delegate = object : ReadWriteProperty<DataSpec, KGradient>
			{
				override fun getValue(
					thisRef: DataSpec,
					property: KProperty<*>
				): KGradient = gradients.getOrPut(id) { default }

				override fun setValue(
					thisRef: DataSpec,
					property: KProperty<*>,
					value: KGradient
				) { gradients[id] = value.sorted() }
			}
			delegate.gated()
		}

	/** Declares a `List<KColor>` config field. See [color] for parameter semantics. */
	protected fun colorList(
		title: Component,
		comment: Component? = null,
		alpha: Boolean = false,
		default: List<KColor> = listOf(),
		factory: () -> KColor = { KColor.WHITE },
		resetKey: Component? = null,
		needsRestart: Boolean = false
	): PropertyDelegateProvider<DataSpec, ReadWriteProperty<DataSpec, List<KColor>>> =
		PropertyDelegateProvider { _, property ->
			val id = property.name.toSnakeCase()
			if (comment != null)
			{
				commentComponents[id] = comment; comments[id] = comment.string
			}
			onClient {
				if (isClothConfigLoaded)
					client.colorList(id, title, comment, alpha, default.map { it.toClothColor(alpha) }, { factory().toClothColor(alpha) }, resetKey)
			}
			types[id] = FieldType.ColorList
			colorLists.putIfAbsent(id, default)
			val delegate = object : ReadWriteProperty<DataSpec, List<KColor>>
			{
				override fun getValue(
					thisRef: DataSpec,
					property: KProperty<*>
				): List<KColor> = colorLists.getOrPut(id) { default }

				override fun setValue(
					thisRef: DataSpec,
					property: KProperty<*>,
					value: List<KColor>
				) { colorLists[id] = value }
			}
			delegate.gated()
		}

	/** Declares a `Map<String, Int>` config field. See [boolean] for parameter semantics. */
	protected fun intMap(
		title: Component,
		comment: Component? = null,
		default: Map<String, Int> = mapOf(),
		resetKey: Component? = null,
		needsRestart: Boolean = false
	): PropertyDelegateProvider<DataSpec, ReadWriteProperty<DataSpec, Map<String, Int>>> =
		PropertyDelegateProvider { _, property ->
			val id = property.name.toSnakeCase()
			if (comment != null)
			{
				commentComponents[id] = comment; comments[id] = comment.string
			}
			onClient {
				client.intMap(id, title, comment, default, resetKey)
			}
			types[id] = FieldType.IntMap
			intMaps.putIfAbsent(id, default)
			val delegate = object : ReadWriteProperty<DataSpec, Map<String, Int>>
			{
				override fun getValue(
					thisRef: DataSpec,
					property: KProperty<*>
				): Map<String, Int> = intMaps.getOrPut(id) { default }

				override fun setValue(
					thisRef: DataSpec,
					property: KProperty<*>,
					value: Map<String, Int>
				) { intMaps[id] = value }
			}
			delegate.gated()
		}

	/** Declares a `Map<String, Long>` config field. See [boolean] for parameter semantics. */
	protected fun longMap(
		title: Component,
		comment: Component? = null,
		default: Map<String, Long> = mapOf(),
		resetKey: Component? = null,
		needsRestart: Boolean = false
	): PropertyDelegateProvider<DataSpec, ReadWriteProperty<DataSpec, Map<String, Long>>> =
		PropertyDelegateProvider { _, property ->
			val id = property.name.toSnakeCase()
			if (comment != null)
			{
				commentComponents[id] = comment; comments[id] = comment.string
			}
			onClient {
				client.longMap(id, title, comment, default, resetKey)
			}
			types[id] = FieldType.LongMap
			longMaps.putIfAbsent(id, default)
			val delegate = object : ReadWriteProperty<DataSpec, Map<String, Long>>
			{
				override fun getValue(
					thisRef: DataSpec,
					property: KProperty<*>
				): Map<String, Long> = longMaps.getOrPut(id) { default }

				override fun setValue(
					thisRef: DataSpec,
					property: KProperty<*>,
					value: Map<String, Long>
				) { longMaps[id] = value }
			}
			delegate.gated()
		}

	/** Declares a `Map<String, Float>` config field. See [boolean] for parameter semantics. */
	protected fun floatMap(
		title: Component,
		comment: Component? = null,
		default: Map<String, Float> = mapOf(),
		resetKey: Component? = null,
		needsRestart: Boolean = false
	): PropertyDelegateProvider<DataSpec, ReadWriteProperty<DataSpec, Map<String, Float>>> =
		PropertyDelegateProvider { _, property ->
			val id = property.name.toSnakeCase()
			if (comment != null)
			{
				commentComponents[id] = comment; comments[id] = comment.string
			}
			onClient {
				client.floatMap(id, title, comment, default, resetKey)
			}
			types[id] = FieldType.FloatMap
			floatMaps.putIfAbsent(id, default)
			val delegate = object : ReadWriteProperty<DataSpec, Map<String, Float>>
			{
				override fun getValue(
					thisRef: DataSpec,
					property: KProperty<*>
				): Map<String, Float> = floatMaps.getOrPut(id) { default }

				override fun setValue(
					thisRef: DataSpec,
					property: KProperty<*>,
					value: Map<String, Float>
				) { floatMaps[id] = value }
			}
			delegate.gated()
		}

	/** Declares a `Map<String, Double>` config field. See [boolean] for parameter semantics. */
	protected fun doubleMap(
		title: Component,
		comment: Component? = null,
		default: Map<String, Double> = mapOf(),
		resetKey: Component? = null,
		needsRestart: Boolean = false
	): PropertyDelegateProvider<DataSpec, ReadWriteProperty<DataSpec, Map<String, Double>>> =
		PropertyDelegateProvider { _, property ->
			val id = property.name.toSnakeCase()
			if (comment != null)
			{
				commentComponents[id] = comment; comments[id] = comment.string
			}
			onClient {
				client.doubleMap(id, title, comment, default, resetKey)
			}
			types[id] = FieldType.DoubleMap
			doubleMaps.putIfAbsent(id, default)
			val delegate = object : ReadWriteProperty<DataSpec, Map<String, Double>>
			{
				override fun getValue(
					thisRef: DataSpec,
					property: KProperty<*>
				): Map<String, Double> = doubleMaps.getOrPut(id) { default }

				override fun setValue(
					thisRef: DataSpec,
					property: KProperty<*>,
					value: Map<String, Double>
				) { doubleMaps[id] = value }
			}
			delegate.gated()
		}

	/** Declares a `Map<String, String>` config field. See [boolean] for parameter semantics. */
	protected fun stringMap(
		title: Component,
		comment: Component? = null,
		default: Map<String, String> = mapOf(),
		resetKey: Component? = null,
		needsRestart: Boolean = false
	): PropertyDelegateProvider<DataSpec, ReadWriteProperty<DataSpec, Map<String, String>>> =
		PropertyDelegateProvider { _, property ->
			val id = property.name.toSnakeCase()
			if (comment != null)
			{
				commentComponents[id] = comment; comments[id] = comment.string
			}
			onClient {
				client.stringMap(id, title, comment, default, resetKey)
			}
			types[id] = FieldType.StringMap
			stringMaps.putIfAbsent(id, default)
			val delegate = object : ReadWriteProperty<DataSpec, Map<String, String>>
			{
				override fun getValue(
					thisRef: DataSpec,
					property: KProperty<*>
				): Map<String, String> = stringMaps.getOrPut(id) { default }

				override fun setValue(
					thisRef: DataSpec,
					property: KProperty<*>,
					value: Map<String, String>
				) { stringMaps[id] = value }
			}
			delegate.gated()
		}

	/** Declares a `Map` of nested [DataSpec] entries. See [spec] for parameter semantics. */
	@Suppress("UNCHECKED_CAST")
	protected fun <T : DataSpec> specMap(
		title: Component,
		comment: Component? = null,
		default: Map<String, T> = mapOf(),
		factory: () -> T,
		resetKey: Component? = null,
		needsRestart: Boolean = false
	): PropertyDelegateProvider<DataSpec, ReadWriteProperty<DataSpec, Map<String, T>>> =
		PropertyDelegateProvider { _, property ->
			val id = property.name.toSnakeCase()
			if (comment != null)
			{
				commentComponents[id] = comment; comments[id] = comment.string
			}
			onClient {
				client.specMap(id, title, comment, default, factory, resetKey)
			}
			types[id] = FieldType.SpecMap(factory) as FieldType<Map<String, T>>
			(specMaps as MutableMap<String, Map<String, T>>).putIfAbsent(id, default)
			val delegate = object : ReadWriteProperty<DataSpec, Map<String, T>>
			{
				override fun getValue(
					thisRef: DataSpec,
					property: KProperty<*>
				): Map<String, T> = specMaps.getOrPut(id) { default }

				override fun setValue(
					thisRef: DataSpec,
					property: KProperty<*>,
					value: Map<String, T>
				) { specMaps[id] = value }
			}
			delegate.gated()
		}

	/**
	 * Declares a `Map` of [Registry] entries, stored as a map of [ResourceLocation] keys. See
	 * [registryList] for parameter semantics.
	 */
	protected fun <T : Any, R : T> registryMap(
		title: Component,
		comment: Component? = null,
		default: Map<String, T> = mapOf(),
		factory: () -> T,
		registry: Registry<T>,
		resetKey: Component? = null,
		subclass: KClass<R>? = null,
		needsRestart: Boolean = false
	): PropertyDelegateProvider<DataSpec, ReadWriteProperty<DataSpec, Map<String, R>>> =
		PropertyDelegateProvider { _, property ->
			val id = property.name.toSnakeCase()
			if (comment != null)
			{
				commentComponents[id] = comment; comments[id] = comment.string
			}
			onClient {
				client.registryMap(id, title, comment, default, factory, registry, resetKey, subclass)
			}
			types[id] = FieldType.RegistryMap
			registryMaps.putIfAbsent(id, default.mapValues { registry.getKey(it.value)!! })
			val delegate = object : ReadWriteProperty<DataSpec, Map<String, R>>
			{
				@Suppress("UNCHECKED_CAST")
				override fun getValue(
					thisRef: DataSpec,
					property: KProperty<*>
				): Map<String, R> = registryMaps.getOrPut(id) {
					default.mapValues { registry.getKey(it.value)!! }
				}.mapValues { registry.get(it.value) ?: factory() } as Map<String, R>

				override fun setValue(
					thisRef: DataSpec,
					property: KProperty<*>,
					value: Map<String, R>
				) { registryMaps[id] = value.mapValues { registry.getKey(it.value)!! } }
			}
			delegate.gated()
		}

	/** Declares a `Map<String, CommonKeyCode>` config field. See [keycode] for parameter semantics. */
	protected fun keycodeMap(
		title: Component,
		comment: Component? = null,
		default: Map<String, CommonKeyCode> = mapOf(),
		factory: () -> CommonKeyCode = CommonKeyCode.Companion::unknown,
		resetKey: Component? = null,
		needsRestart: Boolean = false
	): PropertyDelegateProvider<DataSpec, ReadWriteProperty<DataSpec, Map<String, CommonKeyCode>>> =
		PropertyDelegateProvider { _, property ->
			val id = property.name.toSnakeCase()
			if (comment != null)
			{
				commentComponents[id] = comment; comments[id] = comment.string
			}
			onClient {
				client.keycodeMap(id, title, comment, default, factory, resetKey)
			}
			types[id] = FieldType.KeyCodeMap
			keycodeMaps.putIfAbsent(id, default)
			val delegate = object : ReadWriteProperty<DataSpec, Map<String, CommonKeyCode>>
			{
				override fun getValue(
					thisRef: DataSpec,
					property: KProperty<*>
				): Map<String, CommonKeyCode> = keycodeMaps.getOrPut(id) { default }

				override fun setValue(
					thisRef: DataSpec,
					property: KProperty<*>,
					value: Map<String, CommonKeyCode>
				) { keycodeMaps[id] = value }
			}
			delegate.gated()
		}

	/** Declares a `Map<String, KColor>` config field. See [color] for parameter semantics. */
	protected fun colorMap(
		title: Component,
		comment: Component? = null,
		alpha: Boolean = false,
		default: Map<String, KColor> = mapOf(),
		factory: () -> KColor = { KColor.WHITE },
		resetKey: Component? = null,
		needsRestart: Boolean = false
	): PropertyDelegateProvider<DataSpec, ReadWriteProperty<DataSpec, Map<String, KColor>>> =
	PropertyDelegateProvider { _, property ->
		val id = property.name.toSnakeCase()
		if (comment != null)
		{
			commentComponents[id] = comment; comments[id] = comment.string
		}
		onClient {
			if (isClothConfigLoaded)
				client.colorMap(id, title, comment, alpha, default.mapValues { it.value.toClothColor(alpha) }, { factory().toClothColor(alpha) }, resetKey)
		}
		types[id] = FieldType.ColorMap
		colorMaps.putIfAbsent(id, default)
		val delegate = object : ReadWriteProperty<DataSpec, Map<String, KColor>>
		{
			override fun getValue(
				thisRef: DataSpec,
				property: KProperty<*>
			): Map<String, KColor> = colorMaps.getOrPut(id) { default }

			override fun setValue(
				thisRef: DataSpec,
				property: KProperty<*>,
				value: Map<String, KColor>
			) { colorMaps[id] = value }
		}
		delegate.gated()
	}

	/**
	 * Serializes/deserializes a [DataSpec] by walking its registered [types] and reading from
	 * or writing into the corresponding backing map (e.g. [booleans], [ints]).
	 */
	internal class ConfigCategorySerializer(val factory: () -> DataSpec) :
		KSerializer<DataSpec>
	{
		override val descriptor: SerialDescriptor by lazy {
			with(factory().also { it.init() })
			{
				buildClassSerialDescriptor(title.string)
				{
					types.forEach { (id, type) ->
						element(
							elementName = id,
							descriptor = type.serializer.descriptor,
							annotations = buildList {
								if (id in comments)
								{
									val text = commentText(id)
									add(TomlComment(text))
									add(SerialComment(text))
								}
							}
						)
					}
				}
			}
		}

		override fun deserialize(decoder: Decoder): DataSpec
		{
			return decoder.decodeStructure(descriptor)
			{
				val spec = factory().also { it.init() }
				with(spec)
				{
					while (true)
					{
						when (val index = decodeElementIndex(descriptor))
						{
							in types.entries.indices ->
							{
								val (key, type) = types.entries.toList()[index]
								when (type)
								{
									is FieldType.Category ->
										decodeSerializableElement(descriptor, index, type.serializer)

									is FieldType.Boolean -> booleans[key] =
										decodeSerializableElement(descriptor, index, type.serializer)

									is FieldType.Int -> ints[key] =
										decodeSerializableElement(descriptor, index, type.serializer)

									is FieldType.Long -> longs[key] =
										decodeSerializableElement(descriptor, index, type.serializer)

									is FieldType.Float -> floats[key] =
										decodeSerializableElement(descriptor, index, type.serializer)

									is FieldType.Double -> doubles[key] =
										decodeSerializableElement(descriptor, index, type.serializer)

									is FieldType.String -> strings[key] =
										decodeSerializableElement(descriptor, index, type.serializer)

									is FieldType.Spec -> specs[key] =
										decodeSerializableElement(descriptor, index, type.serializer)

									is FieldType.Registry -> registries[key] =
										decodeSerializableElement(descriptor, index, type.serializer)

									is FieldType.KeyCode -> keycodes[key] =
										decodeSerializableElement(descriptor, index, type.serializer)

									is FieldType.Color -> colors[key] =
										decodeSerializableElement(descriptor, index, type.serializer)

									is FieldType.EnumSelector -> enums[key] =
										decodeSerializableElement(descriptor, index, type.serializer)

									is FieldType.Selector -> selectors[key] =
										decodeSerializableElement(descriptor, index, type.serializer)

									is FieldType.ConfigRef<*> -> configRefs[key] =
										decodeSerializableElement(descriptor, index, type.serializer).id

									is FieldType.IntList -> intLists[key] =
										decodeSerializableElement(descriptor, index, type.serializer)

									is FieldType.LongList -> longLists[key] =
										decodeSerializableElement(descriptor, index, type.serializer)

									is FieldType.FloatList -> floatLists[key] =
										decodeSerializableElement(descriptor, index, type.serializer)

									is FieldType.DoubleList -> doubleLists[key] =
										decodeSerializableElement(descriptor, index, type.serializer)

									is FieldType.StringList -> stringLists[key] =
										decodeSerializableElement(descriptor, index, type.serializer)

									is FieldType.SpecList -> specLists[key] =
										decodeSerializableElement(descriptor, index, type.serializer)

									is FieldType.RegistryList -> registryLists[key] =
										decodeSerializableElement(descriptor, index, type.serializer)

									is FieldType.KeyCodeList -> keycodeLists[key] =
										decodeSerializableElement(descriptor, index, type.serializer)

									is FieldType.ColorList -> colorLists[key] =
										decodeSerializableElement(descriptor, index, type.serializer)

									is FieldType.Gradient -> gradients[key] =
										decodeSerializableElement(descriptor, index, type.serializer)

									is FieldType.IntMap -> intMaps[key] =
										decodeSerializableElement(descriptor, index, type.serializer)

									is FieldType.LongMap -> longMaps[key] =
										decodeSerializableElement(descriptor, index, type.serializer)

									is FieldType.FloatMap -> floatMaps[key] =
										decodeSerializableElement(descriptor, index, type.serializer)

									is FieldType.DoubleMap -> doubleMaps[key] =
										decodeSerializableElement(descriptor, index, type.serializer)

									is FieldType.StringMap -> stringMaps[key] =
										decodeSerializableElement(descriptor, index, type.serializer)

									is FieldType.SpecMap -> specMaps[key] =
										decodeSerializableElement(descriptor, index, type.serializer)

									is FieldType.RegistryMap -> registryMaps[key] =
										decodeSerializableElement(descriptor, index, type.serializer)

									is FieldType.KeyCodeMap -> keycodeMaps[key] =
										decodeSerializableElement(descriptor, index, type.serializer)

									is FieldType.ColorMap -> colorMaps[key] =
										decodeSerializableElement(descriptor, index, type.serializer)
								}
							}

							CompositeDecoder.DECODE_DONE -> break
							else -> error("Unexpected index: $index")
						}
					}
				}
				spec
			}
		}

		override fun serialize(encoder: Encoder, value: DataSpec)
		{
			value.init()
			encoder.encodeStructure(descriptor)
			{
				value.types.entries.forEachIndexed { index, (key, type) ->
					@Suppress("UNCHECKED_CAST")
					when (type)
					{
						is FieldType.Category -> encodeSerializableElement(
							descriptor,
							index,
							type.serializer,
							type.category
						)

						is FieldType.Boolean -> encodeSerializableElement(
							descriptor,
							index,
							type.serializer,
							value.booleans[key]!!
						)

						is FieldType.Int -> encodeSerializableElement(
							descriptor,
							index,
							type.serializer,
							value.ints[key]!!
						)

						is FieldType.Long -> encodeSerializableElement(
							descriptor,
							index,
							type.serializer,
							value.longs[key]!!
						)

						is FieldType.Float -> encodeSerializableElement(
							descriptor,
							index,
							type.serializer,
							value.floats[key]!!
						)

						is FieldType.Double -> encodeSerializableElement(
							descriptor,
							index,
							type.serializer,
							value.doubles[key]!!
						)

						is FieldType.String -> encodeSerializableElement(
							descriptor,
							index,
							type.serializer,
							value.strings[key]!!
						)

						is FieldType.Spec -> encodeSerializableElement(
							descriptor,
							index,
							type.serializer,
							value.specs[key]!!
						)

						is FieldType.Registry -> encodeSerializableElement(
							descriptor,
							index,
							type.serializer,
							value.registries[key]!!
						)

						is FieldType.KeyCode -> encodeSerializableElement(
							descriptor,
							index,
							type.serializer,
							value.keycodes[key]!!
						)

						is FieldType.Color -> encodeSerializableElement(
							descriptor,
							index,
							type.serializer,
							value.colors[key]!!
						)

						is FieldType.EnumSelector -> encodeSerializableElement(
							descriptor,
							index,
							type.serializer as KSerializer<Enum<*>>,
							value.enums[key]!!
						)

						is FieldType.Selector -> encodeSerializableElement(
							descriptor,
							index,
							type.serializer as KSerializer<Any>,
							value.selectors[key]!!
						)

						is FieldType.ConfigRef<*> ->
						{
							val ref = type as FieldType.ConfigRef<ConfigSpec>
							val current = ref.options.find { it.id == value.configRefs[key] } ?: ref.default
							encodeSerializableElement(descriptor, index, ref.serializer, current)
						}

						is FieldType.IntList -> encodeSerializableElement(
							descriptor,
							index,
							type.serializer,
							value.intLists[key]!!
						)

						is FieldType.LongList -> encodeSerializableElement(
							descriptor,
							index,
							type.serializer,
							value.longLists[key]!!
						)

						is FieldType.FloatList -> encodeSerializableElement(
							descriptor,
							index,
							type.serializer,
							value.floatLists[key]!!
						)

						is FieldType.DoubleList -> encodeSerializableElement(
							descriptor,
							index,
							type.serializer,
							value.doubleLists[key]!!
						)

						is FieldType.StringList -> encodeSerializableElement(
							descriptor,
							index,
							type.serializer,
							value.stringLists[key]!!
						)

						is FieldType.SpecList -> encodeSerializableElement(
							descriptor,
							index,
							type.serializer,
							value.specLists[key]!!
						)

						is FieldType.RegistryList -> encodeSerializableElement(
							descriptor,
							index,
							type.serializer,
							value.registryLists[key]!!
						)

						is FieldType.KeyCodeList -> encodeSerializableElement(
							descriptor,
							index,
							type.serializer,
							value.keycodeLists[key]!!
						)

						is FieldType.ColorList -> encodeSerializableElement(
							descriptor,
							index,
							type.serializer,
							value.colorLists[key]!!
						)

						is FieldType.Gradient -> encodeSerializableElement(
							descriptor,
							index,
							type.serializer,
							value.gradients[key]!!
						)

						is FieldType.IntMap -> encodeSerializableElement(
							descriptor,
							index,
							type.serializer,
							value.intMaps[key]!!
						)

						is FieldType.LongMap -> encodeSerializableElement(
							descriptor,
							index,
							type.serializer,
							value.longMaps[key]!!
						)

						is FieldType.FloatMap -> encodeSerializableElement(
							descriptor,
							index,
							type.serializer,
							value.floatMaps[key]!!
						)

						is FieldType.DoubleMap -> encodeSerializableElement(
							descriptor,
							index,
							type.serializer,
							value.doubleMaps[key]!!
						)

						is FieldType.StringMap -> encodeSerializableElement(
							descriptor,
							index,
							type.serializer,
							value.stringMaps[key]!!
						)

						is FieldType.SpecMap -> encodeSerializableElement(
							descriptor,
							index,
							type.serializer,
							value.specMaps[key]!!
						)

						is FieldType.RegistryMap -> encodeSerializableElement(
							descriptor,
							index,
							type.serializer,
							value.registryMaps[key]!!
						)

						is FieldType.KeyCodeMap -> encodeSerializableElement(
							descriptor,
							index,
							type.serializer,
							value.keycodeMaps[key]!!
						)

						is FieldType.ColorMap -> encodeSerializableElement(
							descriptor,
							index,
							type.serializer,
							value.colorMaps[key]!!
						)
					}
				}
			}
		}
	}

	internal val serializer by lazy { ConfigCategorySerializer { this } }
}

/**
 * Applies [action] to this [DataSpec] and every descendant reachable through nested `spec`/
 * `specList`/`specMap` values and (for a [CategorySpec]) [CategorySpec.subcategories].
 */
internal fun DataSpec.forEachDescendant(action: (DataSpec) -> Unit)
{
	action(this)
	specs.values.forEach { it.forEachDescendant(action) }
	specLists.values.forEach { list -> list.forEach { it.forEachDescendant(action) } }
	specMaps.values.forEach { map -> map.values.forEach { it.forEachDescendant(action) } }
	if (this is CategorySpec) subcategories.forEach { it.forEachDescendant(action) }
}

/**
 * Attaches (given a [ConfigSpecCollection.baseFolder] resolving next to [owner]'s own file) and
 * scans every [ConfigSpecCollection] reachable from this [DataSpec]. Called by [ConfigSpec.load].
 */
internal fun DataSpec.attachSpecCollections(owner: ConfigSpec) = forEachDescendant { spec ->
	spec.specCollections.values.forEach { collection ->
		collection.baseFolder = { owner.configFolder.resolve(owner.filename) }
		collection.init()
	}
}

/**
 * Registers the sync channel (a no-op unless [ConfigSpecCollection.synchronized]) for every
 * [ConfigSpecCollection] reachable from this [DataSpec]. Called by [ConfigSpec.init] - unlike
 * [attachSpecCollections], this must run at common-init time on *both* physical sides, since a
 * non-hosting client never calls [ConfigSpec.load] for a [ConfigSpec.Server] owner and still
 * needs its receiver registered.
 */
internal fun DataSpec.registerSpecCollectionNetworking(owner: ConfigSpec) = forEachDescendant { spec ->
	spec.specCollections.values.forEach { it.registerNetwork(owner.mod, "${owner.id}_${it.id}") }
}

/**
 * Wires [DataSpec.accessPredicate], on this [DataSpec] and every descendant, to [owner]'s own
 * [ConfigSpec.predicate] - so every field access anywhere under [owner] is gated by it. Called by
 * [ConfigSpec.init], alongside [registerSpecCollectionNetworking].
 */
internal fun DataSpec.wireAccessPredicate(owner: ConfigSpec) = forEachDescendant { spec ->
	spec.accessPredicate = { owner.predicate() }
}

/**
 * The comment of field [id] as text for the config file. Comments are declared while mods are constructed, before any
 * language is loaded (and a dedicated server never loads mods' translations), so a translatable one resolved then is
 * its key: resolved here instead, from the current language if it has the key, else from the key's mod's own en_us.json.
 */
internal fun DataSpec.commentText(id: String): String
{
	val component = commentComponents[id] ?: return comments[id] ?: ""
	val contents = component.contents as? net.minecraft.network.chat.contents.TranslatableContents ?: return component.string
	val key = contents.key
	val language = net.minecraft.locale.Language.getInstance()
	if (language.has(key)) return component.string
	return ConfigLang.english(key, javaClass.classLoader) ?: component.string
}

/** Mods' own en_us.json translations, read from the classpath on demand (by the key's namespace: `x.<mod>.…`). */
internal object ConfigLang
{
	private val loaded = java.util.concurrent.ConcurrentHashMap<String, Map<String, String>>()

	/** [loader]: the declaring mod's (its spec's class's): another mod's resources aren't visible from Archie's. */
	fun english(key: String, loader: ClassLoader?): String?
	{
		val namespace = key.split('.').getOrNull(1) ?: return null
		val table = loaded.getOrPut(namespace) {
			val path = "assets/$namespace/lang/en_us.json"
			val loaders = listOfNotNull(loader, Thread.currentThread().contextClassLoader, ConfigLang::class.java.classLoader)
			val stream = loaders.firstNotNullOfOrNull { it.getResourceAsStream(path) } ?: return@getOrPut emptyMap()
			stream.use { input ->
				val json = com.google.gson.JsonParser.parseReader(java.io.InputStreamReader(input, Charsets.UTF_8)).asJsonObject
				json.entrySet().associate { it.key to it.value.asString }
			}
		}
		return table[key]
	}
}
