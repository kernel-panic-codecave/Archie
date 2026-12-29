# Getting started

This page sets up Archie, then builds a crate: a block with nine slots, a saved label and a screen.

## Requirements

Archie is for Minecraft 1.21.1. Players need these mods as well:

| Fabric | NeoForge |
|---|---|
| Architectury API | Architectury API |
| Fabric API | KotlinLangForge |
| Fabric Language Kotlin | |

Cloth Config is optional. Without it, config files still work but there's no settings screen.

## Gradle

Add the repository and the artifact for each of your modules:

=== "Common"

	```kotlin
	repositories {
		maven("https://maven.kernelpanicsoft.net/snapshots")
	}

	dependencies {
		modImplementation("net.kernelpanicsoft.archie:archie-core-common:0.1.0-SNAPSHOT")
	}
	```

=== "Fabric"

	```kotlin
	repositories {
		maven("https://maven.kernelpanicsoft.net/snapshots")
	}

	dependencies {
		modImplementation("net.kernelpanicsoft.archie:archie-core-fabric:0.1.0-SNAPSHOT")
	}
	```

=== "NeoForge"

	```kotlin
	repositories {
		maven("https://maven.kernelpanicsoft.net/snapshots")
	}

	dependencies {
		modImplementation("net.kernelpanicsoft.archie:archie-core-neoforge:0.1.0-SNAPSHOT")
	}
	```

Depending on what you use, you'll also need these Kotlin compiler plugins:

- the **serialization** plugin (`org.jetbrains.kotlin.plugin.serialization`) for packets and any other `@Serializable` class
- the **Compose** plugin (`org.jetbrains.kotlin.plugin.compose`) for screens

Give them the same version as Kotlin itself.

Data generation and GameTest support are published separately so they stay out of your released mod:

| Artifact | For |
|---|---|
| `archie-core-datagen-common`, `-fabric`, `-neoforge` | [Data generation](datagen.md) |
| `archie-core-gametest-common`, `-fabric`, `-neoforge` | [GameTest](gametest.md) |

Declare Archie as a dependency in your `fabric.mod.json` and `neoforge.mods.toml` too. Its mod id is `archie`.

## The mod object

Keep your setup in common code and call it from each loader's entrypoint:

```kotlin
object MyMod {
	const val MOD_ID = "mymod"
	val MOD: Mod = Platform.getMod(MOD_ID)

	fun init() {
		MyBlocks.init()
		MyBlockEntities.init()
		MyMenus.init()
	}
}
```

`Mod` and `Platform` are Architectury's. Most of Archie's classes ask for the `Mod`, and `MyMod.MOD % "crate"` is a short way to write the id `mymod:crate`.

## A block with an inventory

### Registering it

```kotlin
object MyBlocks : BlockRegistryHelper<Block>(MyMod.MOD_ID) {
	val CRATE by block("crate") { CrateBlock(blockProperties(Blocks.BARREL) {}) }
}

object MyBlockEntities : ADeferredRegistryHolder<BlockEntityType<*>>(MyMod.MOD, Registries.BLOCK_ENTITY_TYPE) {
	val CRATE: BlockEntityType<CrateBlockEntity> by register("crate") {
		blockEntityType(::CrateBlockEntity) { add(MyBlocks.CRATE) }
	}
}
```

`block` registers the block and an item for it. See [Registries](registries.md).

### The block entity

```kotlin
class CrateBlockEntity(pos: BlockPos, state: BlockState) :
	NBTBlockEntity(MyBlockEntities.CRATE, pos, state), ExtendedMenuProvider {

	@Sync
	var label by stringField { "Crate" }

	val items by itemField(9)

	override fun getDisplayName(): Component = blockState.block.name

	override fun createMenu(id: Int, inventory: Inventory, player: Player): AbstractContainerMenu =
		CrateMenu(id, inventory, this)

	override fun saveExtraData(buf: FriendlyByteBuf) {
		buf.writeBlockPos(blockPos)
	}
}
```

`label` and `items` are saved with the block and loaded again without any more code. `@Sync` also sends `label` to the client. See [Serialization](serialization.md).

`ExtendedMenuProvider` is Architectury's. It lets the server send the block's position along when it opens the menu, so the client can find the same block entity.

### The block

```kotlin
class CrateBlock(properties: Properties) : BaseEntityBlock(properties) {
	override fun codec(): MapCodec<out BaseEntityBlock> = CODEC

	override fun getRenderShape(state: BlockState) = RenderShape.MODEL

	override fun newBlockEntity(pos: BlockPos, state: BlockState): BlockEntity = CrateBlockEntity(pos, state)

	override fun useWithoutItem(
		state: BlockState, level: Level, pos: BlockPos, player: Player, hit: BlockHitResult,
	): InteractionResult {
		val crate = level.getBlockEntity(pos)
		if (player is ServerPlayer && crate is CrateBlockEntity)
			MenuRegistry.openExtendedMenu(player, crate)
		return InteractionResult.sidedSuccess(level.isClientSide)
	}

	companion object {
		val CODEC: MapCodec<CrateBlock> = simpleCodec(::CrateBlock)
	}
}
```

### The menu and screen

```kotlin
class CrateMenu(id: Int, inventory: Inventory, crate: CrateBlockEntity) :
	ComposeBlockContainerMenu<CrateBlockEntity, CrateMenu>(MyMenus.CRATE, id, inventory, crate) {

	override fun registerSlotHandlers() {
		handler("items", tile.items)
	}
}

class CrateScreen(menu: CrateMenu, inventory: Inventory, title: Component) :
	ComposeContainerScreen<CrateMenu>(menu, inventory, title) {

	init {
		start {
			Theme {
				ContainerPanel {
					Slots("items", width = 9, height = 1)
				}
			}
		}
	}
}

object MyMenus : ADeferredRegistryHolder<MenuType<*>>(MyMod.MOD, Registries.MENU) {
	val CRATE: MenuType<CrateMenu> by register("crate") {
		MenuRegistry.ofExtended { id, inventory, buf ->
			val crate = inventory.player.level().getBlockEntity(buf.readBlockPos()) as CrateBlockEntity
			CrateMenu(id, inventory, crate)
		}
	}

	override fun init() {
		super.init()
		listen {
			onClient { MenuRegistry.registerScreenFactory(CRATE, ::CrateScreen) }
		}
	}
}
```

The name `"items"` ties the two together: the menu says which storage it is, the screen says where its slots go. `ContainerPanel` draws the background and adds the player's inventory underneath. See [Screens and layout](gui.md).

### Letting pipes in

This makes the crate work with pipes and anything else that uses the loader's own item system. Add it where you register the block entity:

```kotlin
val CRATE: BlockEntityType<CrateBlockEntity> by register("crate") {
	blockEntityType(::CrateBlockEntity) { add(MyBlocks.CRATE) }
}.apply {
	exposeItemStorage { crate -> crate.items }
}
```

See [Storage](transfer.md#letting-other-mods-use-your-storage) for limiting it to some sides, and for fluids and energy.

## What's left

The crate still needs a blockstate, a model and a name, which you can write by hand or [generate](datagen.md).
