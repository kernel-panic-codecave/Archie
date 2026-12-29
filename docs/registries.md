# Registries

Archie wraps Architectury's `DeferredRegister` so that you can declare entries as properties. There are two base classes to pick from, plus versions for blocks and creative tabs.

## Registering things

Make an object for each registry and declare its entries with `by register(...)`:

```kotlin
object MyItems : ADeferredRegistryHolder<Item>(MyMod.MOD, Registries.ITEM) {
	val GEAR by register("gear") { Item(itemProperties { stacksTo(16) }) }
	val WRENCH by register("wrench") { WrenchItem(itemProperties { stacksTo(1) }) }
}
```

Then call `init()` once from your mod's setup:

```kotlin
MyItems.init()
```

`MyItems.GEAR` is the item itself, so you can use it anywhere an `Item` is wanted. The game creates it when it fills that registry, and reading it before then throws. In practice, only use entries inside functions and other suppliers, not while your objects are being set up.

If you need the `RegistrySupplier` instead, assign it with `=`:

```kotlin
val GEAR: RegistrySupplier<Item> = register("gear") { Item(Item.Properties()) }
```

### Looking entries up

`ADeferredRegistryHolder` is also a map from ids to suppliers, so you can loop over it or look something up by name:

```kotlin
val gear = MyItems["gear"]?.get()

for ((id, supplier) in MyItems) {
	println("$id is ${supplier.get()}")
}
```

### Waiting for registration

Some setup can only happen once the entries exist, such as registering a menu's screen. Do that in `listen`:

```kotlin
object MyMenus : ADeferredRegistryHolder<MenuType<*>>(MyMod.MOD, Registries.MENU) {
	val CRATE: MenuType<CrateMenu> by register("crate") {
		MenuRegistry.ofExtended { id, inventory, buf ->
			CrateMenu(id, inventory, inventory.player.level().getBlockEntity(buf.readBlockPos()) as CrateBlockEntity)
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

### RegistryHelper

`RegistryHelper` does the same job without the map. You give it the `DeferredRegister` yourself:

```kotlin
object MySounds : RegistryHelper<SoundEvent>(DeferredRegister.create(MyMod.MOD_ID, Registries.SOUND_EVENT)) {
	val CLANK by register("clank") { SoundEvent.createVariableRangeEvent(MyMod.MOD % "clank") }
}
```

## Blocks

`BlockRegistryHelper` registers an item along with each block:

```kotlin
object MyBlocks : BlockRegistryHelper<Block>(MyMod.MOD_ID) {
	// The block, and a plain BlockItem
	val CASING by block("casing") { Block(blockProperties(Blocks.IRON_BLOCK) {}) }

	// The block, and your own item
	val REACTOR by block(
		"reactor",
		itemSupplier = { block, properties -> BlockItem(block, properties.stacksTo(1)) },
	) { Block(blockProperties(Blocks.IRON_BLOCK) {}) }

	// Just the block
	val BEAM by register("beam") { Block(blockProperties { noCollission() }) }
}
```

`MyBlocks.init()` registers both the blocks and the items.

## Block entities

`blockEntityType` builds the type from a constructor and the blocks it belongs to:

```kotlin
object MyBlockEntities : ADeferredRegistryHolder<BlockEntityType<*>>(MyMod.MOD, Registries.BLOCK_ENTITY_TYPE) {
	val CRATE: BlockEntityType<CrateBlockEntity> by register("crate") {
		blockEntityType(::CrateBlockEntity) { add(MyBlocks.CRATE) }
	}
}
```

Write the property's type out here. The block entity's own constructor refers back to it, and Kotlin can't work out a type that depends on itself.

## Creative tabs

```kotlin
object MyTabs : CreativeTabRegistryHelper<CreativeModeTab>(MyMod.MOD_ID) {
	val MAIN: CreativeModeTab by create("main") {
		title(Component.translatable("itemGroup.mymod.main"))
		icon { ItemStack(MyItems.GEAR) }
		displayItems { _, output ->
			output.accept(MyItems.GEAR)
			output.accept(MyBlocks.CASING)
		}
	}
}
```

To add an item to a tab that already exists, set it in the item's properties:

```kotlin
val GEAR by register("gear") {
	Item(itemProperties { tab(CreativeModeTabs.INGREDIENTS) })
}
```

## Properties

`blockProperties` and `itemProperties` are builders for the vanilla classes. `blockProperties` can start from a copy of another block:

```kotlin
val casing = blockProperties(Blocks.IRON_BLOCK) {
	strength(4f)
	requiresCorrectToolForDrops()
}

val gear = itemProperties {
	stacksTo(16)
	rarity(Rarity.UNCOMMON)
}
```

## Your own registries

`RegistrarHelper` makes a new registry, for when your mod has its own kind of thing that other mods can add to:

```kotlin
object MyRegistries : RegistrarHelper(MyMod.MOD_ID) {
	val SPELLS: Registrar<Spell> by registry("spells") { syncToClients() }
}
```

Call `MyRegistries.init()` before registering anything in it.

## Ids and holders

Any registered entry has its id and holder as properties:

```kotlin
val id: ResourceLocation = MyItems.GEAR.id
val holder: Holder<Item> = MyItems.GEAR.holder
```

Both only work after the entry has been registered.
