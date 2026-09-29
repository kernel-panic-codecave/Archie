package net.kernelpanicsoft.archie.testing

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import net.kernelpanicsoft.archie.data.common.crafting.CrossLoaderConditions
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Test

class CrossLoaderConditionsTests {
    private fun json(text: String): JsonObject = JsonParser.parseString(text).asJsonObject

    @Test
    fun testNeoForgeConditionsAreGivenToFabric() {
        val file = json("""{"neoforge:conditions": [{"type": "archie:mod_loaded", "mods": ["computercraft"]}], "type": "minecraft:crafting_shapeless"}""")
        val both = CrossLoaderConditions.forBothLoaders(file)
        assertEquals(
            JsonParser.parseString("""[{"condition": "archie:mod_loaded", "mods": ["computercraft"]}]"""),
            both.get("fabric:load_conditions"),
        )
        assertEquals(file.get("neoforge:conditions"), both.get("neoforge:conditions"))
        assertEquals("minecraft:crafting_shapeless", both.get("type").asString)
    }

    @Test
    fun testFabricConditionsAreGivenToNeoForgeNestedAndAll() {
        val file = json(
            """{"fabric:load_conditions": [{"condition": "archie:not", "child": {"condition": "archie:or", "children": [
                {"condition": "archie:mod_loaded", "mods": ["a"]}, {"condition": "archie:platform", "platform": "fabric"}]}}]}""",
        )
        val both = CrossLoaderConditions.forBothLoaders(file)
        assertEquals(
            JsonParser.parseString(
                """[{"type": "archie:not", "child": {"type": "archie:or", "children": [
                    {"type": "archie:mod_loaded", "mods": ["a"]}, {"type": "archie:platform", "platform": "fabric"}]}}]""",
            ),
            both.get("neoforge:conditions"),
        )
    }

    @Test
    fun testAnotherModsConditionIsLeftToItsLoader() {
        val file = json("""{"neoforge:conditions": [{"type": "neoforge:mod_loaded", "modid": "x"}]}""")
        assertSame(file, CrossLoaderConditions.forBothLoaders(file))
        val nested = json("""{"fabric:load_conditions": [{"condition": "archie:not", "child": {"condition": "fabric:all_mods_loaded", "values": ["x"]}}]}""")
        assertSame(nested, CrossLoaderConditions.forBothLoaders(nested))
    }

    @Test
    fun testAFileWithBothOrNeitherIsLeftAlone() {
        val neither = json("""{"type": "minecraft:crafting_shapeless"}""")
        assertSame(neither, CrossLoaderConditions.forBothLoaders(neither))
        val both = json("""{"fabric:load_conditions": [], "neoforge:conditions": []}""")
        assertSame(both, CrossLoaderConditions.forBothLoaders(both))
    }
}
