package net.kernelpanicsoft.archie.data.common.crafting

import com.google.common.hash.HashCode
import com.google.common.hash.Hashing
import com.google.common.hash.HashingOutputStream
import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.google.gson.stream.JsonWriter
import net.kernelpanicsoft.archie.Archie
import net.minecraft.data.CachedOutput
import net.minecraft.data.DataProvider
import net.minecraft.util.GsonHelper
import java.io.ByteArrayOutputStream
import java.io.OutputStreamWriter
import java.nio.charset.StandardCharsets
import java.nio.file.Path

/**
 * Gives a generated file's load conditions to both loaders, whichever one generated it.
 *
 * A loader writes only its own: Fabric a `fabric:load_conditions` list keyed by `condition`,
 * NeoForge a `neoforge:conditions` list keyed by `type`. Archie's conditions are registered with
 * both under the same ids, so a list of only those is written again under the other loader's key,
 * each condition - and every one nested in its `child` or `children` - keyed as that loader keys
 * them. A list naming any condition outside Archie's namespace is left to the loader that wrote
 * it: the other has no reason to know what it means.
 */
object CrossLoaderConditions
{
	/** Fabric's key for a file's conditions, and for which condition each one is. */
	const val FABRIC_CONDITIONS = "fabric:load_conditions"
	const val FABRIC_TYPE = "condition"

	/** NeoForge's key for a file's conditions, and for which condition each one is. */
	const val NEOFORGE_CONDITIONS = "neoforge:conditions"
	const val NEOFORGE_TYPE = "type"

	/**
	 * [file] with its conditions under both loaders' keys, or [file] itself where it has none, has
	 * both already, or names a condition outside Archie's own.
	 */
	fun forBothLoaders(file: JsonObject): JsonObject
	{
		val fabric = file.getAsJsonArray(FABRIC_CONDITIONS)
		val neoforge = file.getAsJsonArray(NEOFORGE_CONDITIONS)
		if ((fabric == null) == (neoforge == null)) return file
		val mirrored = if (fabric != null) rekeyed(fabric, FABRIC_TYPE, NEOFORGE_TYPE) else rekeyed(neoforge!!, NEOFORGE_TYPE, FABRIC_TYPE)
		mirrored ?: return file
		val result = file.deepCopy()
		result.add(if (fabric != null) NEOFORGE_CONDITIONS else FABRIC_CONDITIONS, mirrored)
		return result
	}

	/** [conditions] with each one's [from] key renamed [to], or `null` where any is not Archie's. */
	private fun rekeyed(conditions: JsonArray, from: String, to: String): JsonArray?
	{
		val result = JsonArray()
		for (condition in conditions) result.add(rekeyed(condition, from, to) ?: return null)
		return result
	}

	private fun rekeyed(condition: JsonElement, from: String, to: String): JsonObject?
	{
		val source = condition as? JsonObject ?: return null
		val id = (source.get(from) as? com.google.gson.JsonPrimitive)?.takeIf { it.isString }?.asString ?: return null
		if (id.substringBefore(':') != Archie.MOD_ID) return null
		val result = JsonObject()
		for ((key, value) in source.entrySet())
		{
			result.add(
				if (key == from) to else key,
				when (key)
				{
					"child" -> rekeyed(value, from, to) ?: return null
					"children" -> (value as? JsonArray)?.let { rekeyed(it, from, to) } ?: return null
					else -> value.deepCopy()
				},
			)
		}
		return result
	}

	/**
	 * [inner], with every JSON file written through it given its conditions for both loaders -
	 * see [forBothLoaders]. Written the way [DataProvider.saveStable] writes one, so a file that
	 * gains nothing is byte for byte what it would have been.
	 */
	fun output(inner: CachedOutput): CachedOutput = CachedOutput { path: Path, data: ByteArray, hash: HashCode ->
		val file = if (path.toString().endsWith(".json")) runCatching { JsonParser.parseString(String(data, StandardCharsets.UTF_8)) }.getOrNull() else null
		val both = (file as? JsonObject)?.let(::forBothLoaders)
		if (both == null || both === file) inner.writeIfNeeded(path, data, hash)
		else
		{
			val bytes = ByteArrayOutputStream()
			@Suppress("DEPRECATION", "UnstableApiUsage")
			val hashing = HashingOutputStream(Hashing.sha1(), bytes)
			JsonWriter(OutputStreamWriter(hashing, StandardCharsets.UTF_8)).use { writer ->
				writer.setSerializeNulls(false)
				writer.setIndent("  ")
				GsonHelper.writeValue(writer, both, DataProvider.KEY_COMPARATOR)
			}
			inner.writeIfNeeded(path, bytes.toByteArray(), hashing.hash())
		}
	}
}
