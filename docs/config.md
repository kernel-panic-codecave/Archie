# Config

You describe your settings as Kotlin properties. Archie reads and writes the file, builds the settings screen, and sends server settings to players.

## Defining a config

```kotlin
object MyConfig : ConfigContainer(MyMod.MOD) {
	object Common : ConfigSpec.Common(MyMod.MOD) {
		object Machines : CategorySpec(Component.literal("Machines")) {
			val speed by intSlider(
				title = Component.literal("Speed"),
				comment = Component.literal("Ticks per operation"),
				min = 1,
				max = 200,
				default = 20,
			)
			val explode by boolean(Component.literal("Explode when overheated"), default = true)
		}
	}
}
```

There are three levels:

- **`ConfigContainer`**: all of your mod's configs. Make one.
- **`ConfigSpec`**: one file.
- **`CategorySpec`**: a section of that file, shown as a tab in the settings screen.

Nested objects are found automatically, so there's no list to keep up to date. Call `init()` once when your mod starts, on both the client and the server:

```kotlin
MyConfig.init()
```

Then read a setting like any other property:

```kotlin
if (MyConfig.Common.Machines.explode) {
	// boom
}
```

## Kinds of config

| Class | Loaded | Saved in |
|---|---|---|
| `ConfigSpec.Startup` | Right away, during `init()` | `config/<modid>/` |
| `ConfigSpec.Common` | During mod setup | `config/<modid>/` |
| `ConfigSpec.Client` | During client setup | `config/<modid>/` |
| `ConfigSpec.Server` | When a world starts | `serverconfig/<modid>/` in the world folder |

Reading a setting before its config is loaded throws an exception. So does reading a client config on a dedicated server. If you need a value while registering blocks or items, use `Startup`.

You can have several in one container:

```kotlin
object MyConfig : ConfigContainer(MyMod.MOD) {
	object Client : ConfigSpec.Client(MyMod.MOD) { /* ... */ }
	object Server : ConfigSpec.Server(MyMod.MOD) { /* ... */ }
}
```

The file is named after the config's title. Pass `title` and `id` to change the name shown on screen and the file name.

### Server configs sync over the network

A `ConfigSpec.Server` belongs to a world. Players receive its values when they join, so the client and the server always agree.

Operators (permission level 3 and up) can edit it from the settings screen while they're connected. The change is sent to the server, saved there and passed on to everyone. If anyone else tries, they get a message and the change is undone.

## Settings

Every setting takes a `title`. These are optional:

| Parameter | What it does |
|---|---|
| `default` | The starting value |
| `comment` | Shown as a tooltip, and written above the setting in JSON5 and TOML files |
| `resetKey` | The text of the reset button |
| `needsRestart` | Tells the player to restart after changing it |

Titles and comments can be translatable. For the comment in the file, Archie uses the player's language if it's loaded and your `en_us.json` if not.

| Function | Value |
|---|---|
| `boolean` | `Boolean` |
| `int`, `long`, `float`, `double` | A number |
| `intSlider`, `longSlider` | A number between `min` and `max`, shown as a slider |
| `string` | `String` |
| `color` | `KColor`. Set `alpha = true` to allow transparency |
| `gradient` | `KGradient`, edited on a preview bar |
| `keycode` | `CommonKeyCode`, a key with modifiers |
| `registry` | A block, item or other registry entry |
| `enumSelector` | An enum value |
| `selector` | One of a fixed set of values |
| `spec` | A group of settings, see [Nested settings](#nested-settings) |
| `configRef` | One of several other configs |

Some of these need a bit more information:

```kotlin
enum class Mode { FAST, SAFE }

val mode by enumSelector(Component.literal("Mode"), kclass = Mode::class, default = Mode.FAST)

val fuel by registry(
	title = Component.literal("Fuel"),
	default = Items.COAL,
	registry = BuiltInRegistries.ITEM,
	subclass = Item::class,
)

val size by selector(
	title = Component.literal("Size"),
	kclass = String::class,
	default = "small",
	entries = arrayOf("small", "large"),
)
```

### Lists and maps

Add `List` or `Map` to the name: `intList`, `stringMap`, `colorList`, `registryList` and so on. Maps have string keys. This works for the number types, `string`, `spec`, `registry`, `keycode` and `color`.

```kotlin
val blockedDimensions by stringList(Component.literal("Blocked dimensions"))
val weights by intMap(Component.literal("Weights"), default = mapOf("iron" to 10))
```

## Nested settings

For a group of settings that belong together, or a list of them, extend `DataSpec`:

```kotlin
class Ore : DataSpec(Component.literal("Ore")) {
	var name by string(Component.literal("Name"))
	var amount by int(Component.literal("Amount"), default = 8)
}

object World : CategorySpec(Component.literal("World")) {
	val ores by specList(Component.literal("Ores"), factory = ::Ore)
}
```

`factory` makes an empty one, which Archie then fills in from the file.

## Subcategories

Categories can contain more categories:

```kotlin
object World : CategorySpec(Component.literal("World")) {
	object Caves : CategorySpec(Component.literal("Caves")) {
		val enabled by boolean(Component.literal("Enabled"), default = true)
	}
}
```

To hide a category when it doesn't apply, override `isEnabled`:

```kotlin
object Overheating : CategorySpec(Component.literal("Overheating")) {
	override val isEnabled get() = Machines.explode

	val temperature by int(Component.literal("Temperature"), default = 1200)
}
```

## Folders

If you have a lot of configs, group them with `ConfigGroup`. It becomes a folder on disk and a page in the settings screen:

```kotlin
object MyConfig : ConfigContainer(MyMod.MOD) {
	object Gui : ConfigGroup(Component.literal("GUI")) {
		// config/mymod/gui/hud.json5
		object Hud : ConfigSpec.Client(MyMod.MOD, Component.literal("HUD")) { /* ... */ }
	}
}
```

## Changing settings from code

Declare the setting with `var`, assign it, then save:

```kotlin
MyConfig.Common.Machines.speed = 40
MyConfig.Common.save()
```

## Formats

| Class | File | Notes |
|---|---|---|
| `Json5ConfigSerializer` | `.json5` | Default on Fabric. Has comments |
| `TomlConfigSerializer` | `.toml` | Default on NeoForge. Has comments |
| `JsonConfigSerializer` | `.json` | No comments |

To use the same format on both loaders:

```kotlin
object Common : ConfigSpec.Common(MyMod.MOD) {
	override val fileSerializer = Json5ConfigSerializer
}
```

The file is written again each time it's loaded, which adds any settings that are new in this version. If it can't be read, Archie logs the error, renames it to end in `.corrupted` and starts over with the defaults.

For another format, implement `IConfigSerializer`.

## The settings screen

`init()` registers the screen for you if [Cloth Config](https://modrinth.com/mod/cloth-config) is installed. Players open it from Mod Menu on Fabric, or from the mod list on NeoForge.

With one config, it opens straight away. With more, there's a page to choose from first. Server configs only show up there while you're in a world.
