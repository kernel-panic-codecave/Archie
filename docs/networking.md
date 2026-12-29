# Networking

Packets are Kotlin data classes. You register each one on a channel with a handler, then send it.

## A channel and a packet

```kotlin
@Serializable
data class SetSpeed(val pos: SBlockPos, val speed: Int)

val CHANNEL = NetworkChannel(MyMod.MOD % "main")

fun initNetworking() {
	CHANNEL.serverbound<SetSpeed> { packet, context ->
		val level = context.player.level()
		// change the machine at packet.pos
	}
	CHANNEL.register()
}
```

Then, on the client:

```kotlin
CHANNEL.toServer(SetSpeed(pos, 20))
```

`serverbound` is for packets the client sends to the server. `clientbound` is for packets the server sends to clients. Call `register()` once, after you've added all your packets. One channel is enough for most mods.

`SBlockPos` is a `BlockPos` that kotlinx.serialization knows how to write. There are more of these for other Minecraft types, listed in [Serialization](serialization.md#minecraft-type-serializers).

!!! warning "Check what clients send"
	A modified client can send any packet with any values. In a serverbound handler, check that the player is close enough, that the block is what you expect, and that the numbers are in range.

## Packets that handle themselves

If you'd rather keep the handler with the packet, implement `ServerboundPacket` or `ClientboundPacket`:

```kotlin
@Serializable
data class ToggleMachine(val pos: SBlockPos) : ServerboundPacket {
	override fun handleOnServer(context: IPacketContext) {
		// runs on the server
	}
}

@Serializable
data class ShowMessage(val text: String) : ClientboundPacket {
	override fun handleOnClient(context: IPacketContext) {
		context.player.sendSystemMessage(Component.literal(text))
	}
}
```

They need no handler when you register them, and you can register several at once:

```kotlin
CHANNEL.serverbound(ToggleMachine::class)
CHANNEL.clientbound(ShowMessage::class)
CHANNEL.register()
```

## Sending

| Function | Sends to |
|---|---|
| `toServer(packet)` | The server |
| `toPlayer(player, packet)` | One player |
| `toPlayers(players, packet)` | A list of players |
| `toAllPlayers(packet)` | Everyone on the server |
| `toPlayersInDimension(level, packet)` | Everyone in a dimension |
| `toNearPlayers(level, exclude, x, y, z, radius, packet)` | Everyone within `radius` blocks. `exclude` skips one player and can be `null` |
| `toPlayersTrackingEntity(entity, self, packet)` | Everyone who can see an entity. Set `self` to include the entity itself if it's a player |
| `toPlayersTrackingChunk(level, pos, packet)` | Everyone who has a chunk loaded |

You can pass more than one packet to any of these. Packets that are too big for Minecraft's limit are split up and put back together for you.

## The context

Handlers get an `IPacketContext`:

| Property | What it is |
|---|---|
| `player` | On the server, the player who sent the packet. On the client, the local player |
| `registryAccess` | The registries, including the ones from data packs |
| `minecraft` | The client. Only use it in clientbound handlers |

## Rules for packets

- They must be data classes marked `@Serializable`. Registering anything else throws `IllegalArgumentException`, and so does registering the same class twice.
- Register the same packets in the same order on the client and the server. Packets are told apart by their position in that order, so don't put a registration behind a client-only check.
- Sending a packet you haven't registered throws `IllegalStateException`.

## Custom serializers

If a class can't be marked `@Serializable`, pass a serializer:

```kotlin
CHANNEL.clientbound(Weather::class, WeatherSerializer) { weather, context ->
	// ...
}
```

`serverboundLazy` goes a step further and lets the handler decide when to read the packet. Use it if reading has side effects and you want to check permissions first:

```kotlin
CHANNEL.serverboundLazy(Weather::class, WeatherSerializer) { decode, context ->
	if (context.player.hasPermissions(2)) {
		val weather = decode()
		// ...
	}
}
```

## When you don't need a packet

Archie already sends some things for you:

- Block entity and item fields marked [`@Sync`](serialization.md#sync)
- [Data attachments](serialization.md#data-attachments) declared with `sync = true`
- [Server configs](config.md#server-configs-sync-over-the-network)
