package net.kernelpanicsoft.archie.gametest.internal.tests

import com.mojang.blaze3d.vertex.DefaultVertexFormat
import com.mojang.blaze3d.vertex.VertexFormat
import net.kernelpanicsoft.archie.client.model.ArchieModels
import net.kernelpanicsoft.archie.client.model.DataModel
import net.kernelpanicsoft.archie.client.shader.ArchieRenderTypes
import net.kernelpanicsoft.archie.gametest.ClientGameTest
import net.kernelpanicsoft.archie.gametest.ClientGameTestContext
import net.minecraft.util.RandomSource
import net.minecraft.world.level.block.Blocks

/** Tests models made in code, model loaders and shaders, with those in [ModelProbes]. */
@Suppress("unused")
class ClientModelGameTest {
	/** The dirt block's model is replaced by a bake handler, and the new one is drawn. */
	@ClientGameTest
	fun ClientGameTestContext.testABakeHandlerReplacesAModel() {
		val (model, quads) = computeOnClient { client ->
			val model = client.modelManager.blockModelShaper.getBlockModel(Blocks.DIRT.defaultBlockState())
			model to model.getQuads(Blocks.DIRT.defaultBlockState(), null, RandomSource.create()).size
		}
		assertTrue(ModelProbes.bakes > 0) { "Expected the bake handler to have run" }
		assertTrue(model !is DataModel<*>) { "Expected the data model behind its loader's adapter, found ${model.javaClass}" }
		assertTrue(ModelProbes.asked) { "Expected the adapter to ask the data model for its quads, got $quads" }
	}

	/** A model file with a registered loader is read by it, with its own textures. */
	@ClientGameTest
	fun ClientGameTestContext.testAModelFileIsReadByItsLoader() {
		val model = computeOnClient { ArchieModels.standalone(ModelProbes.LOADED) }
		assertTrue(model is ModelProbes.LoadedModel) { "Expected the loader's model, found ${model?.javaClass}" }
		val particle = (model as ModelProbes.LoadedModel).particleIcon.contents().name()
		assertTrue(particle.path == "block/dirt") { "Expected the file's own particle texture, found $particle" }
	}

	/** A registered shader loads, and a render type drawn with it can be built. */
	@ClientGameTest
	fun ClientGameTestContext.testAShaderLoads() {
		assertTrue(computeOnClient { ModelProbes.shader.instance } != null) { "Expected the shader loaded" }
		val type = computeOnClient {
			ArchieRenderTypes.create("archie_gametest_probe", DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, ModelProbes.shader)
		}
		assertTrue(type.format() == DefaultVertexFormat.POSITION_COLOR) { "Expected the render type built on the shader's format" }
	}
}
