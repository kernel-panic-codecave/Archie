package net.kernelpanicsoft.archie.config

import dev.architectury.platform.Platform
import net.kernelpanicsoft.archie.Archie
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption

/**
 * Reads and writes [ConfigSpec]s in some file format. Archie has them for JSON, JSON5 and TOML. To choose
 * one, override [ConfigSpec.fileSerializer].
 *
 * The functions take the folder to use, because server configs are saved with the world.
 */
interface IConfigSerializer
{
	/** File the given [config] is read from and written to, resolved under [configFolder]. */
	fun configPath(config: ConfigSpec, configFolder: Path = Platform.getConfigFolder()): Path
	/**
	 * Loads [config]'s file, then writes it again to add any new fields. If the file can't be read, it's renamed
	 * to `<file>.corrupted` and replaced by one with the defaults.
	 */
	fun load(config: ConfigSpec, configFolder: Path = Platform.getConfigFolder())
	{
		val path = configPath(config, configFolder)
		if (Files.exists(path))
		{
			try
			{
				val string = Files.readString(path)
				loadString(config, string)
			}
			catch (e: Throwable)
			{
				// Keep the broken file and carry on, so that a typo doesn't stop the game from starting.
				Archie.LOGGER.error("Failed to load config at $path, resetting to defaults. The invalid file was backed up.", e)
				runCatching {
					Files.move(path, path.resolveSibling("${path.fileName}.corrupted"), StandardCopyOption.REPLACE_EXISTING)
				}
			}
		}

		save(config, configFolder)
	}

	/** Parses [string] and populates [config]'s fields from it. Implemented per-format. */
	fun loadString(config: ConfigSpec, string: String)

	/** Writes [config]'s current field values to [configPath], creating parent directories as needed. */
	fun save(config: ConfigSpec, configFolder: Path = Platform.getConfigFolder())
	{
		val path = configPath(config, configFolder)
		try
		{
			Files.createDirectories(path.parent)
			Files.writeString(path, saveString(config))
		}
		catch (e: Throwable)
		{
			throw SerializationException(e)
		}
	}

	/** Renders [config]'s current field values as a file-format string. Implemented per-format. */
	fun saveString(config: ConfigSpec): String

	/** Thrown when a config file can't be written. */
	class SerializationException(cause: Throwable) : Exception(cause)
}