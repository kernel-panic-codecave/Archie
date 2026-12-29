package net.kernelpanicsoft.archie.config

import net.minecraft.network.chat.Component

/**
 * Anything that can be nested in a [ConfigContainer] or [ConfigGroup]: a [ConfigSpec], a [ConfigGroup] or a
 * [ConfigSpecCollection].
 */
sealed interface ConfigNode {
    /** The name shown in the config screen. */
    val title: Component

    /** The name used for files and folders. */
    val id: String
}
