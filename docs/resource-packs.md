# Reload listeners

`SerializationReloadListener` loads your own files from resource packs or data packs. You describe a file as a `@Serializable` class, and Archie finds and reads them each time packs are loaded.

## Loading files

```kotlin
@Serializable
data class Planet(
	val name: String,
	val gravity: Float = 1f,
)

object Planets : SerializationReloadListener<Planet>(
	format = Json { ignoreUnknownKeys = true },
	serializer = Planet.serializer(),
	directory = "planets",
	fileExtension = ".json",
) {
	var all: Map<ResourceLocation, Planet> = emptyMap()
		private set

	override fun apply(
		prepared: Map<ResourceLocation, Planet>,
		resourceManager: ResourceManager,
		profiler: ProfilerFiller,
	) {
		all = prepared
	}
}
```

Register it when your mod starts:

```kotlin
ReloadListenerRegistry.register(PackType.SERVER_DATA, Planets, MyMod.MOD % "planets")
```

`PackType.SERVER_DATA` reads from data packs (`data/<namespace>/planets/`). For resource packs (`assets/<namespace>/planets/`), use `PackType.CLIENT_RESOURCES` and only register it on the client:

```kotlin
withMinecraftClient {
	ReloadListenerRegistry.register(PackType.CLIENT_RESOURCES, Skins, MyMod.MOD % "skins")
}
```

## How files are found

- Every namespace is searched, so other mods and packs can add files.
- Subfolders are included. `data/mymod/planets/inner/mars.json` gets the id `mymod:inner/mars`.
- If two packs have the same file, the one higher in the pack list is used.
- A file that can't be read is logged and skipped. The others still load.

If your folder also has files you don't want to read, override `shouldLoadResource`:

```kotlin
override fun shouldLoadResource(fileLocation: ResourceLocation) = !fileLocation.path.endsWith(".template.json")
```

## Other formats

`format` can be any text format for kotlinx.serialization. Archie includes three:

| Format | Class |
|---|---|
| JSON | `kotlinx.serialization.json.Json` |
| JSON5 | `io.github.xn32.json5k.Json5` |
| TOML | `net.peanuuutz.tomlkt.Toml` |

If your class has Minecraft types in it, such as `SResourceLocation`, use `SerializationManager.json` or give your own format `SerializationManager.module`. See [Serialization](serialization.md#minecraft-type-serializers).

## Sending them to clients

Data packs are only loaded on the server. If the client needs the data, send it in a [packet](networking.md) when a player joins and again after a reload.
