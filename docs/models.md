# Models and shaders

These are for when a JSON model isn't enough: models that change with a block entity, your own model formats, and your own shaders. Fabric and NeoForge each do this differently. Archie gives you one version that works on both.

Everything here is client code. Register it while your mod is being constructed, not in client setup, because the game may already be loading resources by then:

```kotlin
fun init() {
	onClient { MyModels.register() }
}
```

## Models that depend on a block entity

A chunk's blocks are only drawn again when something changes, which makes this much cheaper than a block entity renderer. It suits things like covers, facades and pipes.

First, have the block entity say what to draw:

```kotlin
data class CoverData(val cover: BlockState)

class PipeBlockEntity(pos: BlockPos, state: BlockState) :
	NBTBlockEntity(MyBlockEntities.PIPE, pos, state), ModelDataSource<CoverData> {

	@Sync
	var cover by field<SResourceLocation?> { null }

	override fun modelData(): CoverData? =
		cover?.let { CoverData(BuiltInRegistries.BLOCK.get(it).defaultBlockState()) }
}
```

The data is read by other threads while a chunk is built, so don't change it after you've returned it.

Then write a model that uses it. This one draws the original model, plus the cover:

```kotlin
class CoverModel(private val original: BakedModel) : DataModel<CoverData>(CoverData::class.java) {
	override fun quads(
		state: BlockState?, side: Direction?, random: RandomSource, data: CoverData?, renderType: RenderType?,
	): List<BakedQuad> {
		val quads = original.getQuads(state, side, random)
		if (data == null) return quads
		val cover = requireMinecraftClient.blockRenderer.getBlockModel(data.cover)
		return quads + cover.getQuads(data.cover, side, random)
	}

	override fun useAmbientOcclusion() = original.useAmbientOcclusion()
	override fun isGui3d() = original.isGui3d
	override fun usesBlockLight() = original.usesBlockLight()
	override fun isCustomRenderer() = original.isCustomRenderer
	override fun getParticleIcon(): TextureAtlasSprite = original.particleIcon
	override fun getTransforms(): ItemTransforms = original.transforms
	override fun getOverrides(): ItemOverrides = original.overrides
}
```

`data` is `null` when there's no block entity, for example when the model is drawn as an item.

If it draws anything that isn't solid, override `renderTypes` to say which layers it uses, and check `renderType` in `quads`.

Last, swap it in for the block's normal model:

```kotlin
ModelBakeEvents.register { context ->
	context.replace(MyBlocks.PIPE) { _, model -> CoverModel(model!!) }
}
```

When the data changes, tell the game to draw the block again. Call this on the client:

```kotlin
ArchieModels.refresh(blockEntity)
```

`ArchieModels` can also tell you which layers another model uses (`renderTypesOf`) and get its quads for one of them (`quadsOf`). `BakedQuads.transform` moves or turns quads with a matrix.

## Your own model format

With `ModelLoaders`, you read the model file yourself. The JSON names your loader:

```json
{
  "loader": "mymod:tube",
  "textures": { "particle": "mymod:block/tube" }
}
```

And your code turns it into a model:

```kotlin
object TubeGeometry : Geometry {
	override fun bake(context: GeometryContext): BakedModel {
		val sprite = context.sprite(context.material("particle"))
		return TubeModel(sprite)
	}
}

fun registerLoaders() {
	ModelLoaders.register(MyMod.MOD % "tube") { json, _ -> TubeGeometry }
}
```

`json` is the whole file, so you can add any keys you want. The second value reads the vanilla parts, such as elements and transforms. If your model is made out of others, name them in `dependencies()` and get them with `context.bake(id)`.

## Extra models

The game only loads models that a block or item uses. To load another one, for a moving part or a block entity renderer:

```kotlin
CustomModelRegistry.register(MyMod.MOD, MyMod.MOD % "block/gear_spinning")
```

Then get it when you draw:

```kotlin
val gear: BakedModel? = ArchieModels.standalone(MyMod.MOD % "block/gear_spinning")
```

## Shaders

Register a core shader and keep the handle:

```kotlin
object MyShaders {
	val GLOW = ArchieShaders.register(MyMod.MOD % "glow", DefaultVertexFormat.POSITION_COLOR)
}
```

This loads `assets/mymod/shaders/core/glow.json` along with its vertex and fragment shaders, and loads it again when resources are reloaded.

To draw with it, make a `RenderType`:

```kotlin
object MyRenderTypes {
	val GLOW: RenderType = ArchieRenderTypes.create(
		name = "mymod_glow",
		format = DefaultVertexFormat.POSITION_COLOR,
		mode = VertexFormat.Mode.QUADS,
		shader = MyShaders.GLOW,
		transparency = ArchieRenderTypes.Transparency.ADDITIVE,
		writeDepth = false,
	)
}
```

| Transparency | Result |
|---|---|
| `NONE` | Opaque |
| `TRANSLUCENT` | Normal see-through blending. This is the default |
| `ADDITIVE` | Adds light, for glows |
| `LIGHTNING` | Adds light, scaled by the colour's alpha |

The other options are `cull`, `depthTested`, `lightmap`, `viewOffset` and `lines`.

To set uniforms, use `MyShaders.GLOW.instance`. It's `null` until resources have loaded.
