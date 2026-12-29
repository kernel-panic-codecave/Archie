# Events

Archie doesn't have its own event bus. For game events, use [Architectury's](https://docs.architectury.dev/api/events).

What it has is two hooks, one for data generation and one for GameTest. Both loaders start those differently, and the hooks give you one place to add your code.

| Hook | Fires when | Artifact |
|---|---|---|
| `ADatagenEvents.GATHER_DATA` | Data generation starts | `archie-core-datagen` |
| `AGametestEvents.REGISTER_GAME_TEST` | Tests are being collected | `archie-core-gametest` |

## Using them

Add your mod to the hook, then create an object that handles it:

```kotlin
object MyModDatagen : ADatagenEventObject(MyMod.MOD) {
	override fun ADataGenerator.handler() {
		// add providers
	}
}

object MyModTests : AGameTestEventObject(MyMod.MOD) {
	override fun AGametestEvents.ArchieGameTestBuilder.handler() {
		// register test classes
	}
}
```

```kotlin
fun initDevelopment() {
	if (ADataGeneratorPlatform.isDataGen) {
		ADatagenEvents += MyMod.MOD
		MyModDatagen.init()
	}
	if (AGameTestPlatform.isGameTest) {
		AGametestEvents += MyMod.MOD
		MyModTests.init()
	}
}
```

Forgetting the `+=` line is the usual reason a handler never runs.

`ADataGeneratorPlatform` and `AGameTestPlatform` are in the main Archie artifact, so you can check them anywhere. The rest is in the separate artifacts. If those are only on your development classpath, keep this code in a source set or module that isn't shipped.

[Data generation](datagen.md) and [GameTest](gametest.md) cover what goes inside the handlers.

## Making your own

`AEventObject` and `ABasicEventObject` are the classes these are built on. `ABasicEventObject` wraps a single Architectury event listener in an object:

```kotlin
object ServerStarted : ABasicEventObject<LifecycleEvent.ServerState>() {
	override val event = LifecycleEvent.SERVER_STARTED
	override val handler = LifecycleEvent.ServerState { server -> println("${server.motd} is up") }
}
```

Call `ServerStarted.init()` once to register it.

`AEventObject` is for events that several mods listen to and that should only reach the mod they're about. You're unlikely to need it unless you're writing a library too. `ADatagenEvents` is a good example to copy from.
