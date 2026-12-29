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
 * This colour as a Cloth Config one. Only call it if [isClothConfigLoaded], since the class doesn't exist
 * otherwise.
 */
internal fun KColor.toClothColor(alpha: Boolean): me.shedaniel.math.Color =
	if (alpha) me.shedaniel.math.Color.ofTransparent(argb) else me.shedaniel.math.Color.ofOpaque(rgb)

/**
 * A group of config fields. Declare each field as a delegated property:
 * ```kotlin
 * object General : CategorySpec(Component.literal("General")) {
 *     val maxItems by int(Component.literal("Max Items"), default = 64)
 * }
 * ```
 * A field is saved under its property's name in snake_case.
 *
 * Use [CategorySpec] for the sections of a config. Extend this directly for values nested in a field, with
 * [spec], [specList] or [specMap].
 *
 * @param title the name shown in the config screen
 * @param id the name used in the file
 */
@Suppress("unused")
abstract class DataSpec(val title: Component, val id: String = title.string.toSnakeCase())
{
	/** Builds the config screen's entries. */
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
	 * The fields declared with [configSpecList] and [configSpecMap]. Not in [types], because they're saved in
	 * files of their own.
	 */
	internal val specCollections: MutableMap<String, ConfigSpecCollection<*>> = linkedMapOf()

	/**
	 * Whether the fields are shown in the config screen. Override it with a getter to make it depend on another
	 * field.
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
	 * Whether the fields can be used yet. If not, reading or setting one throws, e.g. for a client config on a
	 * dedicated server or before the file is loaded. Set by [wireAccessPredicate].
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
	 * A `Boolean` field, shown as a toggle. Setting it doesn't save the file, so call [ConfigSpec.save]
	 * afterwards.
	 *
	 * @param title the name shown in the config screen
	 * @param comment a description, shown as a tooltip and written to the file if the format has comments
	 * @param default the value until another is set
	 * @param resetKey the label of the reset button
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
	 * An `Int` field shown as a slider. See [boolean] for the other parameters.
	 *
	 * @param min the lowest value
	 * @param max the highest value
	 * @param default the value until another is set, halfway between [min] and [max] by default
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
	 * A field holding another [DataSpec]. See [boolean] for the other parameters.
	 *
	 * @param default the value until another is loaded
	 * @param factory creates an empty one to load a saved value into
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
	 * A list of configs with a file each, which can be added and removed in the config screen. The property
	 * gives you the [ConfigSpecList] itself. See [boolean] for the other parameters.
	 *
	 * @param directory the folder for the files, next to this config's own. The property's name by default.
	 * @param synchronized whether the server controls the entries. Only for fields of a [ConfigSpec.Server].
	 * @param factory creates the entry with a given id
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
	 * A field that points at one of several configs. The screen has a button to choose one and another to edit
	 * it. Only the chosen config's id is saved. See [boolean] for the other parameters.
	 *
	 * @param options the configs to choose from
	 * @param default the config used until another is chosen, or if the saved one is no longer an option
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
	 * A field holding an entry of a [Registry], saved as its id. See [boolean] for the other parameters.
	 *
	 * @param registry the registry to choose from
	 * @param subclass only offers entries of this type in the config screen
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
	 * A colour, shown with a colour picker. See [boolean] for the other parameters.
	 *
	 * @param alpha whether transparency can be changed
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
	 * A field holding a value of an enum, shown as a button that goes through them. See [boolean] for the other
	 * parameters.
	 *
	 * @param kclass the enum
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
	 * A field holding one of [entries], shown as a button that goes through them. See [boolean] for the other
	 * parameters.
	 *
	 * @param kclass the type of the values
	 * @param entries the values to choose from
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
	 * A list of [Registry] entries, saved as their ids. See [registry] for the other parameters.
	 *
	 * @param factory gives the value for a saved id that's no longer in [registry]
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

	/** A gradient of colour stops from 0 to 1, edited on a preview bar. See [color] for the parameters. */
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
 * Loads every [ConfigSpecCollection] declared as a field here or further down, from folders next to
 * [owner]'s file.
 */
internal fun DataSpec.attachSpecCollections(owner: ConfigSpec) = forEachDescendant { spec ->
	spec.specCollections.values.forEach { collection ->
		collection.baseFolder = { owner.configFolder.resolve(owner.filename) }
		collection.init()
	}
}

/**
 * Sets up syncing for every [ConfigSpecCollection] declared as a field here or further down. Unlike
 * [attachSpecCollections], this must also run on clients that never load [owner]'s file.
 */
internal fun DataSpec.registerSpecCollectionNetworking(owner: ConfigSpec) = forEachDescendant { spec ->
	spec.specCollections.values.forEach { it.registerNetwork(owner.mod, "${owner.id}_${it.id}") }
}

/** Makes every field here and further down follow [owner]'s [predicate][ConfigSpec.predicate]. */
internal fun DataSpec.wireAccessPredicate(owner: ConfigSpec) = forEachDescendant { spec ->
	spec.accessPredicate = { owner.predicate() }
}

/**
 * The comment of the field [id], as text for the config file. Comments are declared before any language is
 * loaded, so a translatable one is looked up here: in the current language, or else in the mod's en_us.json.
 * A dedicated server only has the latter.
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

/** Looks up translations in mods' en_us.json files. The key's second part must be the mod id. */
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
