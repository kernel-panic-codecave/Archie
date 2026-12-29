# Serialization

Most of this page is about saving data: declare a field on a block entity or an item, and Archie writes it to NBT and reads it back. The rest covers attaching data to things you didn't write, and using [kotlinx.serialization](https://github.com/Kotlin/kotlinx.serialization) with Minecraft's types and codecs.

## Block entities

Extend `NBTBlockEntity` and declare fields with `by`:

```kotlin
class FurnaceBlockEntity(pos: BlockPos, state: BlockState) :
	NBTBlockEntity(MyBlockEntities.FURNACE, pos, state) {

	var burnTime by intField()
	var owner by stringField { "nobody" }
	val items by itemField(3)
	val energy by energyField(10_000)
}
```

The braces hold the default. Fields are saved under their name in snake_case, so `burnTime` becomes `burn_time`.

When you set a field, the block entity is marked as changed. You don't need to call `setChanged()`. If a saved value can't be read any more, for example because you changed the field's type, that field goes back to its default and the others still load.

### Field types

| Kind | Functions |
|---|---|
| Numbers | `byteField`, `shortField`, `intField`, `longField`, `floatField`, `doubleField`, and unsigned `ubyteField`, `ushortField`, `uintField`, `ulongField` |
| Other simple values | `booleanField`, `stringField` |
| Anything serializable | `field` |
| Collections | `listField`, `mapField` |
| Storage | `itemField`, `fluidField`, `energyField` |
| Several storages | `itemListField`, `itemMapField`, `fluidListField`, `fluidMapField`, `energyListField`, `energyMapField` |
| Other holders | `nestedField`, `nestedListField`, `nestedMapField` |

`field` takes any `@Serializable` type:

```kotlin
@Serializable
data class Recipe(val input: SResourceLocation, val ticks: Int)

var recipe by field<Recipe?> { null }
```

Treat the value you get as read-only and assign a new one to change it. Changing something inside it won't be saved:

```kotlin
recipe = recipe?.copy(ticks = 100)
```

### Lists and maps

These notice changes, so you can edit them directly:

```kotlin
val history by listField<String> { emptyList() }
val counts by mapField<Int> { emptyMap() }

fun record(name: String) {
	history.add(name)
	counts[name] = (counts[name] ?: 0) + 1
}
```

Map keys are always strings.

### Storage fields

Storage fields make an inventory, tank or battery that saves itself:

```kotlin
val input by itemField(1, filter = { it.item == Items.COAL })
val tank by fluidField(FluidStack.bucketAmount() * 4)
val energy by energyField(10_000, onUpdate = { updateLight() })
```

`filter` limits what can go in, and `onUpdate` runs after each change. The list and map versions hold a number of storages you can add to while the game runs. See [Storage](transfer.md).

### Nested holders

If part of your block entity has fields of its own, put them in a separate `NBTHolder`:

```kotlin
class Module : NBTHolder by NBTHolder.create() {
	var name by stringField()
	var level by intField { 1 }
}

val modules by nestedListField { Module() }

fun addModule() {
	modules.add { Module() }.name = "Speed"
	modules.touch()
}
```

Call `touch()` after changing a field inside an entry, since the outer block entity can't see that on its own. Adding and removing entries is noticed.

The function you give to `nestedListField` gets the entry's saved tag. If your entries come in different types, save the type as a field and read it there to decide which class to make.

## Items

`NBTHolder.item(stack)` stores fields on an item stack, using the same functions:

```kotlin
class BagData(stack: ItemStack) : NBTHolder by NBTHolder.item(stack) {
	var uses by intField()
	val items by itemField(27)
}

override fun use(level: Level, player: Player, hand: InteractionHand): InteractionResultHolder<ItemStack> {
	val stack = player.getItemInHand(hand)
	BagData(stack).uses++
	return InteractionResultHolder.consume(stack)
}
```

Changes are written to the stack as you make them. Make a new `BagData` each time you need one; it's only a view of the stack.

`NBTHolder.fluid(stack)` does the same for a `FluidStack`. `NBTHolder.create()` isn't tied to anything, and you save and load it yourself with `saveToTag` and `loadFromTag`.

## `@Sync` { #sync }

Fields stay on the server unless you mark them with `@Sync`:

```kotlin
class FurnaceBlockEntity(pos: BlockPos, state: BlockState) :
	NBTBlockEntity(MyBlockEntities.FURNACE, pos, state) {

	@Sync
	var burnTime by intField()

	var internalCounter by intField()
}
```

The client gets `burnTime` when the chunk loads and again each time it changes, so a renderer can read it from the block entity. Screens can watch it too, see [Showing synced values](gui.md#showing-synced-values).

Every change sends an update, so avoid syncing something that changes each tick unless the client needs it.

!!! warning "Synced fields can be written by clients"
	A screen can set a synced field, and the server accepts the new value while the player has that menu open. A modified client can do the same with any synced field of the menu, except for item, fluid and energy storages, which the server never lets clients change. Don't use a synced field as the only record of something players shouldn't control. Keep the real value in a field without `@Sync`, or check it on the server before using it.

## Data attachments

Attachments add data to things that aren't yours, such as players, mobs, vanilla block entities and items.

```kotlin
object MyAttachments : AttachmentRegistry(MyMod.MOD_ID) {
	val mana by intAttachment(sync = true, copyOnDeath = true) { 100 }
	val nickname by stringAttachment(itemComponent = true)
}

var Player.mana: Int by MyAttachments.mana
```

Call `MyAttachments.init()` when your mod starts. After that it's an ordinary property:

```kotlin
player.mana -= 10
```

There's a function for each simple type, and `attachment` for anything serializable:

```kotlin
val home by attachment<SBlockPos> { BlockPos.ZERO }
```

| Option | What it does |
|---|---|
| `sync` | Sends changes to players who can see the entity or block entity |
| `copyOnDeath` | Keeps the value when a player dies |
| `itemComponent` | Lets you use it on item stacks, stored as a data component |

You can also use the attachment directly, with `get`, `set`, `has`, `remove`, `modify`, `getOrThrow` and `getOrCreate`:

```kotlin
MyAttachments.mana.modify(player) { it + 5 }
```

A few things to know:

- For item stacks you need `itemComponent = true`. Without it, using a stack throws.
- `ServerLevel` works too and is saved with the world, but `sync` does nothing there. Send a [packet](networking.md) if clients need the value.
- On entities, block entities and levels, reading a value that was never set saves the default. If you want to know whether it was set, call `has` before reading it.

## Minecraft type serializers

kotlinx.serialization doesn't know Minecraft's classes, so Archie has serializers for the common ones. Use these names as the property type:

| Use | For |
|---|---|
| `SBlockPos` | `BlockPos` |
| `SChunkPos` | `ChunkPos` |
| `SGlobalPos` | `GlobalPos` |
| `SVec3` | `Vec3` |
| `SVec3i` | `Vec3i` |
| `SBlockHitResult` | `BlockHitResult` |
| `SResourceLocation` | `ResourceLocation` |
| `SItemStack` | `ItemStack` |
| `SFriendlyByteBuf` | `FriendlyByteBuf` |

```kotlin
@Serializable
data class Waypoint(val name: String, val pos: SBlockPos, val icon: SItemStack)
```

They're the same types with a different name, so you can pass a normal `BlockPos` or `ItemStack`.

They work in packets, NBT fields, attachments and configs. For your own formats, use the ready-made ones in `SerializationManager`, which are `json`, `nbt` and `cbor`:

```kotlin
val text = SerializationManager.json.encodeToString(Waypoint.serializer(), waypoint)
```

For a `ResourceKey`, make a `ResourceKeySerializer` with the registry it belongs to. `ResourceKeySerializer.DIMENSION` is there already.

### Adding your own

If you have a serializer for someone else's class, add it once and it works everywhere above:

```kotlin
SerializationManager {
	module {
		contextual(Vector3f::class, Vector3fSerializer)
	}
}
```

Then mark the property's type with `@Contextual`.

## Codecs

You can turn a codec into a serializer and back:

```kotlin
val biomeSerializer: KSerializer<Holder<Biome>> = Biome.CODEC.kSerializer

val waypointCodec: Codec<Waypoint> = Waypoint.serializer().codec
val waypointStreamCodec: StreamCodec<RegistryFriendlyByteBuf, Waypoint> = Waypoint.serializer().streamCodec
```

So you can write a `@Serializable` class once and use it where Minecraft asks for a `Codec`, such as a data component or a recipe.

To use a codec inside a serializable class, make an object for it:

```kotlin
object RaritySerializer : KSerializer<Rarity> by Rarity.CODEC.kSerializer

@Serializable
data class Loot(@Serializable(with = RaritySerializer::class) val rarity: Rarity)
```

Codecs work with JSON and NBT. If you need one with another `DynamicOps`, register it with `SerializationManager { registerDynamicOp(...) { ... } }`.

There are also shortcuts for writing to a buffer:

```kotlin
fun send(buf: RegistryFriendlyByteBuf, waypoint: Waypoint) {
	buf.write(waypoint)
}

fun receive(buf: RegistryFriendlyByteBuf): Waypoint = buf.read()
```

## Working with NBT

Archie uses [knbt](https://github.com/BenWoodworth/knbt) for NBT, and `toMinecraft` and `fromMinecraft` convert between its tags and Minecraft's:

```kotlin
val tag: CompoundTag = buildCompoundTag {
	put("count", 42)
	put("label", "hello")
}

val back: NbtCompound = tag.fromMinecraft
val again: CompoundTag = back.toMinecraft
```

`buildListTag` builds a list, `mergeToCompoundTag` adds to a tag you already have, and `forEachTag` loops over either kind.

To turn a class into a tag:

```kotlin
val encoded: Tag = SerializationManager.nbt.encodeToNbtTagRootless(waypoint).toMinecraft
val decoded: Waypoint = SerializationManager.nbt.decodeFromNbtTagRootless(encoded.fromMinecraft!!)
```

Use the `Rootless` versions. knbt's own functions wrap the result in an extra tag.

`buildComponentPatch` builds a `DataComponentPatch` in the same way.
