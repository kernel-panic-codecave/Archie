# Utilities

Small helpers that Archie uses itself and that you can use too. They're in `net.kernelpanicsoft.archie.util`.

## Ids

`%` makes a `ResourceLocation` from a mod or a namespace:

```kotlin
val crate = MyMod.MOD % "crate"          // mymod:crate
val stone = "minecraft" % "stone"        // minecraft:stone
```

`/` and `+` add to one:

```kotlin
crate / "lid"            // mymod:crate/lid
crate + "_open"          // mymod:crate_open
"block" / crate          // mymod:block/crate
```

## Text

`buildComponent` puts a `Component` together from pieces:

```kotlin
val message = buildComponent {
	text("Stored: ")
	text("$amount") { style { color = KColor.ORANGE.toTextColor() } }
}
```

You can also build and send one at once:

```kotlin
player.sendSystemMessage { text("Done!") }
```

## Client and server

`onClient` runs its block only in the game client, and `onServer` only on a dedicated server. The block isn't loaded on the other side, so it can use client-only classes:

```kotlin
onClient { MyScreens.register() }
```

`foldEnv` returns a value from one of two blocks:

```kotlin
val name = foldEnv(client = { "client" }, server = { "server" })
```

!!! note
	These check which program is running. A singleplayer world has a server inside the client, so there `onServer` never runs. To check which side a piece of game logic is on, use `level.isClientSide`.

For the running game itself:

| Client | Server | |
|---|---|---|
| `minecraftClient` | `minecraftServer` | `null` if there isn't one |
| `requireMinecraftClient` | `requireMinecraftServer` | Throws if there isn't one |
| `withMinecraftClient { }` | `withMinecraftServer { }` | Runs the block if there is one |

`minecraftClient` is also `null` during data generation.

## Blocks and items

```kotlin
val stone = blockProperties(Blocks.STONE) { strength(2f) }
val single = itemProperties { stacksTo(1) }
```

These and `blockEntityType` are explained in [Registries](registries.md#properties).

## Arrays

```kotlin
val names: Array<String> = buildArray {
	add("first")
	if (extra) add("second")
}
```

## Reflection

`getReflection` and `setReflection` read and write a private field by name:

```kotlin
val secret: Int = thing.getReflection("secret")
thing.setReflection("secret", 5)
```

Minecraft's own fields have different names in a released Fabric game, so for those use a mixin accessor or an access widener.
