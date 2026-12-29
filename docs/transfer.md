# Storage

Archie has item, fluid and energy storage that works the same on both loaders. It's built on [Common Storage Lib](https://github.com/terrarium-earth/Common-Storage-Lib), which is included in Archie.

## Making a storage

The simplest way is a field on a block entity or item, which also saves it:

```kotlin
class TankBlockEntity(pos: BlockPos, state: BlockState) :
	NBTBlockEntity(MyBlockEntities.TANK, pos, state) {

	val items by itemField(9)                              // 9 slots
	val tank by fluidField(FluidStack.bucketAmount() * 4)  // 1 tank, 4 buckets
	val energy by energyField(10_000)                      // holds 10,000
}
```

Use `fluidField(limit, size = 3)` for more than one tank. `limit` applies to each tank.

You can also make one directly, with `ArchieItemStorage(9)`, `ArchieFluidStorage(limit, 1)` or `ArchieEnergyStorage(10_000)`.

Item and fluid storages take a `filter` for what they accept, and all of them take an `onUpdate` that runs when the contents change:

```kotlin
val fuel by itemField(1, filter = { it.item == Items.COAL }, onUpdate = { startBurning() })
```

## Items

Each slot has the usual `ItemStack` operations:

```kotlin
val slot = items[0]
val stack: ItemStack = slot.getItem()
slot.set(ItemStack(Items.DIAMOND, 4))
val taken: ItemStack = slot.remove(2)
```

`getItem()` gives you a copy. Changing it does nothing until you `set` it.

To put something in wherever it fits, insert it into the storage:

```kotlin
val inserted: Long = items.insert(ItemResource.of(Items.IRON_INGOT), 64, false)
```

An `ItemResource` is an item and its components, without an amount. The last argument is `simulate`. Pass `true` to find out how much would fit without changing anything. `extract` works the same way.

## Fluids

```kotlin
val fluid: FluidStack = tank[0].getFluid()
val filled: Long = tank.insert(FluidResource.of(Fluids.WATER), FluidStack.bucketAmount(), false)
```

!!! note "Amounts differ between loaders"
	A bucket is 81,000 on Fabric and 1,000 on NeoForge. Use `FluidStack.bucketAmount()` instead of writing a number.

## Energy { #archieenergystorage }

```kotlin
val accepted: Long = energy.insert(500, false)
val used: Long = energy.extract(20, false)
val stored = energy.getStoredAmount()
val capacity = energy.getCapacity()
```

`energy.set(amount)` sets the stored amount directly.

## Letting other mods use your storage

Pipes and cables can't see your storage until you expose it. Do that where you register the block entity:

```kotlin
object MyBlockEntities : ADeferredRegistryHolder<BlockEntityType<*>>(MyMod.MOD, Registries.BLOCK_ENTITY_TYPE) {
	val TANK: BlockEntityType<TankBlockEntity> by register("tank") {
		blockEntityType(::TankBlockEntity) { add(MyBlocks.TANK) }
	}.apply {
		exposeItemStorage { tank -> tank.items }
		exposeFluidStorage { tank -> tank.tank }
		exposeEnergyStorage { tank -> tank.energy }
	}
}
```

This registers with the loader's own system, so it works with mods that have never heard of Archie.

To treat sides differently, take the direction as well. Return `null` for a side that shouldn't connect:

```kotlin
exposeItemStorage { tank, side -> if (side == Direction.DOWN) null else tank.items }
```

`side` is `null` when whoever is asking doesn't care about the side.

Items can expose an inventory with `exposeItemStorage` too. Only mods that use Common Storage Lib can see those:

```kotlin
MyItems.BAG.exposeItemStorage { stack, _ -> BagData(stack).items }
```

## Using other blocks' storage

To move things into or out of a neighbour, look it up through Common Storage Lib:

```kotlin
val target = ItemApi.BLOCK.find(level, pos.above(), Direction.DOWN)
val moved = target?.insert(ItemResource.of(Items.IRON_INGOT), 1, false) ?: 0
```

`FluidApi.BLOCK` and `EnergyApi.BLOCK` work the same way. The direction is the side of the *target* that you're touching.

## Wiring storage into a menu

In a [container menu](gui.md#container-screens), give each storage a name:

```kotlin
class TankMenu(id: Int, inventory: Inventory, tank: TankBlockEntity) :
	ComposeBlockContainerMenu<TankBlockEntity, TankMenu>(MyMenus.TANK, id, inventory, tank) {

	override fun registerSlotHandlers() {
		handler("items", tile.items)
	}
}
```

Then place the slots in the screen with the same name:

```kotlin
Slots("items", width = 9, height = 1)
```

The third argument of `handler` decides what players can put in. This makes an output slot that nothing can be placed in:

```kotlin
handler("output", tile.output) { false }
```

`handler` takes any Common Storage Lib item storage, including vanilla containers that library has wrapped.

To show a tank or energy, use the [`FluidTank` and `EnergyBar`](widgets.md#progress-energy-and-fluids) widgets.
