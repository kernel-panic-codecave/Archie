# GameTest

GameTests run inside a real copy of the game. Archie supports two kinds:

- **Server tests** use Minecraft's own GameTest system, for testing blocks, storage and other game logic.
- **Client tests** open a real client and use your screens by clicking and typing.

It's a separate artifact, for development only:

```kotlin
modImplementation("net.kernelpanicsoft.archie:archie-core-gametest-fabric:0.1.0-SNAPSHOT")
```

Use `-common` and `-neoforge` in your other modules.

## Setting it up

List your test classes in an `AGameTestEventObject`:

```kotlin
object MyModTests : AGameTestEventObject(MyMod.MOD) {
	override fun AGametestEvents.ArchieGameTestBuilder.handler() {
		server { register<CrateTests>() }
		client { register<CrateScreenTests>() }
	}
}
```

There's also `common { }` for tests that run on both. Start it from your mod's setup, only when testing:

```kotlin
if (AGameTestPlatform.isGameTest) {
	AGametestEvents += MyMod.MOD
	MyModTests.init()
}
```

### Run configurations

=== "Fabric"

	```kotlin
	loom {
		runs {
			create("gametest") {
				server()
				property("fabric-api.gametest")
				property("archie.gametest", "true")
				property("archie.gametest.side", "server")
				property("archie.gametest.modid", "mymod")
			}
			create("gametestClient") {
				client()
				property("fabric-api.gametest")
				property("archie.gametest", "true")
				property("archie.gametest.side", "client")
				property("archie.gametest.modid", "mymod")
			}
		}
	}
	```

=== "NeoForge"

	```kotlin
	loom {
		runs {
			create("gametest") {
				server()
				property("neoforge.enableGameTest", "true")
				property("neoforge.gameTestServer", "true")
				property("archie.gametest", "true")
				property("archie.gametest.side", "server")
				property("archie.gametest.modid", "mymod")
				property("kotlinx.coroutines.debug", "off")
			}
			create("gametestClient") {
				client()
				property("neoforge.enableGameTest", "true")
				property("archie.gametest", "true")
				property("archie.gametest.side", "client")
				property("archie.gametest.modid", "mymod")
				property("kotlinx.coroutines.debug", "off")
			}
		}
	}
	```

`archie.gametest.modid` picks which mods to test. Without it, Archie's own tests run too.

Run them with:

```bash
./gradlew :fabric:runGametest
./gradlew :fabric:runGametestClient
```

The task fails if any test does.

## Server tests

Write each test as an extension of `GameTestHelper`:

```kotlin
class CrateTests {
	@GameTest(template = EMPTY)
	fun GameTestHelper.stacksStopAt64() {
		val storage = ArchieItemStorage(1)
		val inserted = storage.insert(ItemResource.of(Items.STONE), 80, false)

		assertEquals(64L, inserted)
		assertEquals(64, storage[0].getItem().count)
		succeed()
	}
}
```

`EMPTY` is an empty structure that comes with Archie, for tests that don't need any blocks. A test has to call `succeed()`, or it times out.

`assertEquals`, `assertTrue` and `expectThrows` come from Archie. Everything else on `GameTestHelper` is vanilla.

## Client GameTest DSL

A client test extends `ClientGameTestContext`:

```kotlin
class CounterScreenTests {
	@ClientGameTest
	fun ClientGameTestContext.buttonAddsOne() {
		setScreen { CounterScreen() }
		waitForScreen<CounterScreen> {
			node("Button") {
				click()
				waitForComposeIdle()
			}
			assertEquals(1, computeOnClient { screen.count })
		}
	}
}
```

A client run fails if it finds no tests at all. Tests run one after another. If a screen doesn't need a world, open it straight from the title screen as above, which is much faster.

Tests run on their own thread, so read the game's state inside `computeOnClient { }` and change it inside `runOnClient { }`.

### Finding widgets

Each widget is a node with a name, such as `"Button"`, `"Checkbox"` or `"Column"`. `node` waits for one to appear and then runs the block on it. Nest them to be more exact:

```kotlin
node("Column") {
	node("Row") {
		assertChildNames("Box", "Text")
	}
}
```

If there's more than one, `nodes` gives you all of them in order:

```kotlin
node("Column") {
	val buttons = nodes("Button")
	buttons[1] { click() }
}
```

Your own widgets are named by the first argument of `Layout`.

### Using them

| Function | What it does |
|---|---|
| `click()` | Clicks the middle of it. Pass a number for another mouse button |
| `hover()` | Moves the mouse over it |
| `scroll(x, y)` | Scrolls over it |
| `type("text")` | Types into whatever has focus, so click a text field first |
| `pressKey(key)` | Presses a key |

Call `waitForComposeIdle()` afterwards to let the screen update.

For anything lower-level, such as holding a button down, use `getInput()`:

```kotlin
node("Slider") {
	hover()
	context.getInput().holdMouse(0)
	waitForComposeIdle()
	assertRenderState(TextureStates.CLICKED)
	context.getInput().releaseMouse(0)
}
```

### Checking them

| Function | What it checks |
|---|---|
| `assertRenderState(state)` | Which [theme state](themes.md) it's drawn in, such as `TextureStates.FOCUSED` |
| `assertChildNames(...)` | The names of its children, in order |
| `assertHasDescendant(name)` | That something is inside it |
| `assertAllDescendantsSized()` | That nothing inside it has a size of zero |

`describeTree()` returns the whole tree as text, which helps when a test can't find something.

### Dialogs

Dialogs open on a layer above the screen. `node` looks at the top one unless you tell it otherwise:

```kotlin
node("Button", layer = LayerSelector.Base) { click() }
waitFor { _ -> layerCount == 2 }
node("Button", layer = LayerSelector.Top) { click() }
waitFor { _ -> layerCount == 1 }
```

### In a world

Container screens need a real block, so open a world first:

```kotlin
@ClientGameTest
fun ClientGameTestContext.crateOpens() {
	withWorld {
		withSingleplayer {
			val pos = waitForPlayer().blockPosition().above()
			placeTileAndWaitForScreen<CrateBlockEntity, CrateScreen>(pos, MyBlocks.CRATE.defaultBlockState()) {
				assertTrue(hasNode("Slot")) { "There are no slots" }
			}
		}
	}
}
```

`placeTileAndWaitForScreen` places the block, opens its menu and waits for the screen. To do it in steps, use `placeTileAndOpenMenu` and `waitForTile`.

`withSingleplayer` also gives you the server, with `server.runCommand("time set day")`, `runOnServer` and `computeOnServer`.

To test against a dedicated server, which is slower but catches code that relies on both sides being in one game:

```kotlin
withWorld {
	withServer(Properties()) {
		withConnection {
			waitForPlayer()
		}
	}
}
```

### Screenshots

`takeScreenshot("name")` saves a picture. `assertScreenshotEquals("name")` compares the screen to a template image, and `assertScreenshotContains("name")` looks for the template somewhere on it.

They're in `build/gametests/screenshots/`, with your templates in `templates` and the new ones in `captures`. Pictures change with the window size and graphics card, so check nodes and states where you can.

## Running from JUnit

`GameTestRunner` starts the game from a JUnit test, so each GameTest shows up in your IDE's results:

```kotlin
class GameTests {
	@TestFactory
	fun tests() = GameTestRunner.tests("mymod", "mymod") {
		server { register<CrateTests>() }
	}
}
```

The first argument is your mod id. The second is how your Gradle projects are named: `"mymod"` means it runs `:mymod-fabric:runGametest` and `:mymod-neoforge:runGametest`.

It does nothing until you turn it on, since it launches the game. Do that in your test task:

```kotlin
tasks.test {
	useJUnitPlatform()
	systemProperty("archie.junit.gametest", "true")
	systemProperty("archie.junit.gametest.root", rootProject.rootDir.absolutePath)
	systemProperty("archie.junit.gametest.matrix", "fabric:server,fabric:client")
}
```

The matrix picks which loaders and sides to run. Leave it out for all four. If you use Stonecutter and have projects like `:mymod:fabric:1.21.1`, set `archie.junit.gametest.version` to the Minecraft version as well.
