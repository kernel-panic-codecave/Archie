# Data generation

Data generation writes your JSON files for you: blockstates, models, translations, recipes and tags. You describe them once in common code, and it works from either loader.

It's a separate artifact, since players don't need it:

```kotlin
modImplementation("net.kernelpanicsoft.archie:archie-core-datagen-fabric:0.1.0-SNAPSHOT")
```

Use `-common` and `-neoforge` in your other modules, and make sure it doesn't end up as a dependency of your released mod.

## Setting it up

Put your providers in an `ADatagenEventObject`:

```kotlin
object MyModDatagen : ADatagenEventObject(MyMod.MOD) {
	override fun ADataGenerator.handler() {
		client {
			blockStates { simpleBlockWithItem(MyBlocks.CASING) }
			itemModels { basicItem(MyItems.GEAR) }
			languages {
				add(MyBlocks.CASING, "Machine Casing")
				add(MyItems.GEAR, "Gear")
			}
		}
		common {
			blockTags { BlockTags.MINEABLE_WITH_PICKAXE += MyBlocks.CASING }
			recipes { output ->
				// ...
			}
		}
	}
}
```

And start it from your mod's setup, only when generating data:

```kotlin
if (ADataGeneratorPlatform.isDataGen) {
	ADatagenEvents += MyMod.MOD
	MyModDatagen.init()
}
```

### Run configurations

Add a run to each loader's `build.gradle.kts`. These are for Architectury Loom:

=== "Fabric"

	```kotlin
	loom {
		runs {
			create("datagen") {
				client()
				property("archie.datagen", "true")
				property("archie.datagen.client", "true")
				property("archie.datagen.server", "true")
				property("fabric-api.datagen")
				property("fabric-api.datagen.modid", "mymod")
				property("fabric-api.datagen.output-dir", file("src/main/generated").absolutePath)
				runDir = "build/datagen"
			}
		}
	}
	```

=== "NeoForge"

	```kotlin
	loom {
		runs {
			create("datagen") {
				data()
				property("archie.datagen", "true")
				property("archie.datagen.client", "true")
				property("archie.datagen.server", "true")
				property("kotlinx.coroutines.debug", "off")
				programArgs("--all", "--mod", "mymod")
				programArgs("--output", file("src/main/generated").absolutePath)
			}
		}
	}
	```

Then add the output to your resources and run it:

```kotlin
sourceSets.main {
	resources.srcDir("src/main/generated")
}
```

```bash
./gradlew :fabric:runDatagen
```

You don't need a `fabric-datagen` entrypoint in `fabric.mod.json`.

Set `archie.datagen.client` or `archie.datagen.server` to `false` to skip that half.

## What you can generate

| In | Function | Makes |
|---|---|---|
| `client` | `blockStates` | Blockstates, with their block and item models |
| `client` | `blockModels`, `itemModels` | Models on their own |
| `client` | `languages` | Translations |
| `common` | `blockTags`, `itemTags`, `fluidTags`, `entityTags`, `biomeTags` | Tags |
| `common` | `recipes` | Recipes and their advancements |

For anything else, use `addProvider` with a vanilla `DataProvider`:

```kotlin
addProvider { output -> MyProvider(output) }
```

If something goes wrong in a provider, the error is logged and the others still run. To stop instead, create the provider yourself and pass `true` for `exitOnError`:

```kotlin
blockStates { output ->
	object : ABlockStateProvider(output, MyMod.MOD, true) {
		override fun generate() {
			simpleBlockWithItem(MyBlocks.CASING)
		}
	}
}
```

## Blockstates and models

There's a function for each of the vanilla shapes:

```kotlin
blockStates {
	val texture = blockTexture(MyBlocks.CASING)

	simpleBlockWithItem(MyBlocks.CASING)
	logBlock(MyBlocks.LOG)
	stairsBlock(MyBlocks.STAIRS, texture)
	slabBlock(MyBlocks.SLAB, texture, texture)
}
```

There are also ones for fences, gates, walls, panes, doors, trapdoors, buttons, pressure plates and signs. If you know NeoForge's `BlockStateProvider`, the names and parameters are the same.

When a block's model depends on its state, go through the states:

```kotlin
getVariantBuilder(MyBlocks.LAMP).forAllStates { state ->
	val name = if (state.getValue(BlockStateProperties.LIT)) "lamp_on" else "lamp_off"
	AConfiguredModel.builder()
		.modelFile(blockModels().cubeAll(name, modLoc("block/$name")))
		.build()
}
```

Every state needs a model, or generation fails. `forAllStatesExcept` ignores properties that don't change the look, such as `waterlogged`. For blocks made of separate parts, use `getMultipartBuilder`.

Item models:

```kotlin
itemModels {
	basicItem(MyItems.GEAR)
	withExistingParent("wrench", "item/handheld").texture("layer0", modLoc("item/wrench"))
}
```

`modLoc` makes an id in your mod and `mcLoc` one in `minecraft`.

## Translations

```kotlin
languages {
	add(MyBlocks.CASING, "Machine Casing")
	add("message.mymod.full", "The tank is full")
}

languages("de_de") {
	add(MyBlocks.CASING, "Maschinengehäuse")
}
```

Adding the same key twice is an error.

## Recipes

```kotlin
recipes { output ->
	shaped {
		category = RecipeCategory.MISC
		result = MyItems.GEAR
		count = 4
		pattern {
			+" X "
			+"X X"
			+" X "
		}
		key { 'X' to Items.IRON_INGOT }
	}.unlockedBy(Items.IRON_INGOT).save(output)

	shapeless {
		category = RecipeCategory.MISC
		result = MyBlocks.CASING
		ingredients {
			2 of MyItems.GEAR
			1 of ItemTags.PLANKS
		}
	}.unlockedBy(MyItems.GEAR).save(output)

	smelting {
		category = RecipeCategory.MISC
		result = Items.IRON_INGOT
		ingredient = Ingredient.of(MyItems.GEAR)
		experience = 0.1f
		cookingTime = 200
	}.unlockedBy(MyItems.GEAR).save(output)
}
```

`blasting` and `smoking` work like `smelting`. For cooking recipes, all five values are required.

`unlockedBy` makes the recipe show up in the recipe book once the player has that item. Without it, the recipe still works but isn't unlocked.

### Custom ingredients

These go beyond a list of items, and work on both loaders:

| Ingredient | Matches |
|---|---|
| `AAllIngredient` | Items that match all of the given ingredients |
| `AAnyIngredient` | Items that match at least one |
| `AComponentsIngredient` | Items with certain components |
| `ACustomDataIngredient` | Items with certain custom data |

```kotlin
val burnableLogs: Ingredient = AAllIngredient.of(
	Ingredient.of(ItemTags.LOGS),
	Ingredient.of(ItemTags.LOGS_THAT_BURN),
)
```

To make your own, implement `IACustomIngredient`, give it a serializer, and register that with `IACustomIngredientSerializer.register` in your mod's setup. Its `vanilla` property turns it into a normal `Ingredient`. The ingredient classes are in the main Archie artifact, since the game needs them to load the recipes.

## Tags

```kotlin
val MACHINES: TagKey<Block> = TagKey.create(Registries.BLOCK, MyMod.MOD % "machines")
val MACHINE_ITEMS: TagKey<Item> = TagKey.create(Registries.ITEM, MyMod.MOD % "machines")
```

```kotlin
blockTags {
	MACHINES += MyBlocks.CASING
	BlockTags.MINEABLE_WITH_PICKAXE += MACHINES
}

itemTags {
	copy(MACHINES, MACHINE_ITEMS)
	ACommonTags.Items.INGOTS_COPPER += MyItems.COPPER_INGOT
}
```

`+=` takes an entry, an id or another tag. Use `*=` for ids and tags that might not exist, such as ones from another mod. `copy` fills an item tag from a block tag, and needs `blockTags` to come first.

`ACommonTags` has the shared `c:` tags that most mods use.

## Conditions

A condition decides whether a recipe is loaded. Put it after `save`:

```kotlin
shapeless {
	category = RecipeCategory.MISC
	result = MyItems.GEAR
	ingredients { 1 of Items.IRON_NUGGET }
}.unlockedBy(Items.IRON_NUGGET).save(output, MyMod.MOD % "gear_from_nugget") {
	mod("create") and !platform(NEOFORGE)
}
```

| Condition | True when |
|---|---|
| `mod("create")` | The mod is installed. With several ids, all of them |
| `registry(Registries.ITEM, id)` | The entry exists |
| `platform(FABRIC)`, `platform(NEOFORGE)` | Running on that loader |
| `TRUE`, `FALSE` | Always, or never |

Combine them with `and`, `or`, `xor`, `eql` and `!`. There are opposites too: `nand`, `nor`, `xnor` and `neql`.

To use one condition for several recipes, wrap the output:

```kotlin
val withCreate = output.withCondition { mod("create") }
```

The files are written so that both loaders understand them, so you only need to generate once.

To add a condition type, implement `IACondition` and register it with `IACondition.register` in your mod's setup.
