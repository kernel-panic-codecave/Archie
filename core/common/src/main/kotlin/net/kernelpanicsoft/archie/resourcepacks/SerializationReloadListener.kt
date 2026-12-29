package net.kernelpanicsoft.archie.resourcepacks

import com.mojang.logging.LogUtils
import kotlinx.serialization.KSerializer
import kotlinx.serialization.StringFormat
import net.minecraft.resources.FileToIdConverter
import net.minecraft.resources.ResourceLocation
import net.minecraft.server.packs.resources.ResourceManager
import net.minecraft.server.packs.resources.SimplePreparableReloadListener
import net.minecraft.util.profiling.ProfilerFiller
import org.slf4j.Logger
import java.io.InputStreamReader

/**
 * Loads the files in a resource or data pack folder with kotlinx.serialization, each time packs are
 * reloaded. Register it with Architectury's `ReloadListenerRegistry`.
 * ```kotlin
 * object MachineLoader : SerializationReloadListener<Machine>(
 *     format = Json { ignoreUnknownKeys = true },
 *     serializer = Machine.serializer(),
 *     directory = "machines",
 *     fileExtension = ".json",
 * ) {
 *     var machines = mapOf<ResourceLocation, Machine>()
 *
 *     override fun apply(prepared: Map<ResourceLocation, Machine>, manager: ResourceManager, profiler: ProfilerFiller) {
 *         machines = prepared
 *     }
 * }
 * ```
 *
 * @param T what each file contains
 * @param format the files' format, e.g. JSON
 * @param serializer reads the files
 * @param directory the folder to look in, inside each namespace
 * @param fileExtension the extension to look for, with the dot
 */
abstract class SerializationReloadListener<T>(
    private val format: StringFormat,
    private val serializer: KSerializer<T>,
    private val directory: String,
    private val fileExtension: String,
) : SimplePreparableReloadListener<Map<ResourceLocation, T>>() {

    companion object {
        private val LOGGER: Logger = LogUtils.getLogger()
    }

    /** Whether to load a file. Override it to skip some of the files in the folder. */
    protected open fun shouldLoadResource(fileLocation: ResourceLocation): Boolean = true

    /** Reads every file. Those that can't be read are logged and skipped. */
    override fun prepare(
        resourceManager: ResourceManager,
        profiler: ProfilerFiller,
    ): Map<ResourceLocation, T> {
        val dataMap = mutableMapOf<ResourceLocation, T>()
        val fileToIdConverter = FileToIdConverter(directory, fileExtension)

        for ((fileLocation, resource) in fileToIdConverter.listMatchingResources(resourceManager)) {
            if (!shouldLoadResource(fileLocation)) continue
            val resourceId = fileToIdConverter.fileToId(fileLocation)
            try {
                InputStreamReader(resource.open()).use { reader ->
                    dataMap[resourceId] = format.decodeFromString(serializer, reader.readText())
                }
            } catch (e: Exception) {
                LOGGER.error("Couldn't parse data file {} from {}", resourceId, fileLocation, e)
            }
        }
        return dataMap
    }
}
