package net.kernelpanicsoft.archie.config.serializer

import net.kernelpanicsoft.archie.config.ConfigSpec
import net.kernelpanicsoft.archie.config.IConfigSerializer
import java.nio.file.Path

/** Saves nothing. Use it for a config that shouldn't have a file. Encoding to or from a string throws. */
object NullConfigSerializer : IConfigSerializer
{
	override fun configPath(config: ConfigSpec, configFolder: Path): Path
	{
		throw UnsupportedOperationException()
	}

	override fun loadString(config: ConfigSpec, string: String)
	{
		throw UnsupportedOperationException()
	}

	override fun saveString(config: ConfigSpec): String
	{
		throw UnsupportedOperationException()
	}

	override fun load(config: ConfigSpec, configFolder: Path) = Unit

	override fun save(config: ConfigSpec, configFolder: Path) = Unit
}