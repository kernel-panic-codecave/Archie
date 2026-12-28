![Archie](core/common/src/main/resources/assets/archie/banner.png)

[![CurseForge downloads](https://badges.moddingx.org/curseforge/downloads/1029738?style=flat)](https://www.curseforge.com/minecraft/mc-mods/archie)
[![MC versions](https://badges.moddingx.org/curseforge/versions/1029738?style=flat)](https://www.curseforge.com/minecraft/mc-mods/archie)

<!-- Badges from https://github.com/ModdingX/ModBadges. CurseForge takes the numeric project id. -->

Archie is a library for writing Minecraft mods in Kotlin. It works on Fabric and NeoForge, and lets you share most of your code between them using Architectury.

If you're a player, you only need Archie because another mod uses it. Install it with the mods listed under [Requirements](#requirements).

If you're a modder, it gives you:

- GUIs written with Compose
- saved data for block entities and items, with optional syncing to the client
- config files with a generated settings screen
- packets defined as Kotlin data classes
- item, fluid and energy storage that works with each loader's own system
- helpers for registries, data generation and GameTests

Archie is still in development, so expect the API to change. The guides are at [docs.kernelpanicsoft.net/Archie](https://docs.kernelpanicsoft.net/Archie/).

## Requirements

Minecraft 1.21.1, plus:

| Fabric | NeoForge |
|---|---|
| [Architectury API](https://modrinth.com/mod/architectury-api) | [Architectury API](https://modrinth.com/mod/architectury-api) |
| [Fabric API](https://modrinth.com/mod/fabric-api) | [KotlinLangForge](https://modrinth.com/mod/kotlin-lang-forge) |
| [Fabric Language Kotlin](https://modrinth.com/mod/fabric-language-kotlin) | |

[Cloth Config](https://modrinth.com/mod/cloth-config) is optional. You need it to open the config screens in game.

## Adding it to your mod

Only snapshot builds are available for now:

```kotlin
repositories {
	maven("https://maven.kernelpanicsoft.net/snapshots")
}

dependencies {
	// In your Fabric module. Use archie-core-neoforge or archie-core-common in the others.
	modImplementation("net.kernelpanicsoft.archie:archie-core-fabric:0.1.0-SNAPSHOT")
}
```

Data generation and GameTest support are separate, so they don't end up in your players' game. Add `archie-core-datagen-fabric` or `archie-core-gametest-fabric` (or the `-neoforge` versions) to your development setup if you want them.

## Examples

### Screens

Screens are Compose functions. When the state changes, the screen updates.

```kotlin
class CounterScreen : ComposeScreen(Component.literal("Counter")) {
	override fun init() {
		super.init()
		start {
			var count by remember { mutableStateOf(0) }
			Column {
				Text(Component.literal("Count: $count"))
				Button(onClick = { count++ }) { Text(Component.literal("Add one")) }
			}
		}
	}
}
```

There are widgets for the usual machine GUI parts, such as item slots, fluid tanks, energy bars, text fields, tabs and scrolling lists. Resource packs can change how they look. See the [GUI guide](docs/gui.md).

### Saved data

Extend `NBTBlockEntity` and declare your fields. Archie saves and loads them for you. Fields marked `@Sync` are also sent to the client.

```kotlin
class MachineBlockEntity(pos: BlockPos, state: BlockState) : NBTBlockEntity(TYPE, pos, state) {
	@Sync
	var progress: Int by field(Int.serializer()) { 0 }
	val inventory by itemField(9)
}
```

See the [serialization guide](docs/serialization.md).

### Config

Each setting is a property. Archie writes the file and builds the settings screen from it. Server settings are saved with the world and sent to players when they join.

```kotlin
object MyConfig : ConfigContainer(MOD) {
	object Gameplay : ConfigSpec.Server(MOD, Component.literal("Gameplay")) {
		object Machines : CategorySpec(Component.literal("Machines")) {
			var speed by intSlider(
				title = Component.literal("Speed"),
				comment = Component.literal("Ticks per operation"),
				min = 1, max = 200, default = 20,
			)
		}
	}
}
```

Call `MyConfig.init()` when your mod starts, then read the value with `MyConfig.Gameplay.Machines.speed`. See the [config guide](docs/config.md).

### Packets

```kotlin
@Serializable
data class SetSpeed(val speed: Int)

val CHANNEL = NetworkChannel(MOD % "main")

// When your mod starts:
CHANNEL.serverbound<SetSpeed> { packet, context ->
	// runs on the server
}
CHANNEL.register()

// From the client:
CHANNEL.toServer(SetSpeed(20))
```

See the [networking guide](docs/networking.md).

### Storage

This lets pipes and other mods use your block's inventory on both loaders:

```kotlin
MACHINE.exposeItemStorage { machine -> machine.inventory }
```

There are fluid and energy versions too. See the [storage guide](docs/transfer.md).

## Building Archie

```bash
./gradlew build
```

| Folder | What's in it |
|---|---|
| `core` | The library |
| `datagen` | Data generation |
| `gametest` | GameTest support |
| `test` | A test mod for trying things out |

Each one is split into `common`, `fabric` and `neoforge`. [Stonecutter](https://stonecutter.kikugie.dev/) adds the Minecraft version to the project path, so this starts the game on Fabric:

```bash
./gradlew :core:fabric:1.21.1:runClient
```

And these run the tests, first on the server, then in the client:

```bash
./gradlew :gametest:fabric:1.21.1:runGametest
./gradlew :gametest:fabric:1.21.1:runGametestClient
```

## Bugs and questions

Please [open an issue](https://github.com/kernel-panic-codecave/Archie/issues).

## License

[GPL-3.0-or-later](LICENSE.md)
