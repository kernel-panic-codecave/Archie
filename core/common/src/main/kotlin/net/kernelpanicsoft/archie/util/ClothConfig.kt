package net.kernelpanicsoft.archie.util

import dev.architectury.platform.Platform
import net.kernelpanicsoft.archie.APlatform

/** Cloth Config's mod id: `cloth-config` on Fabric and `cloth_config` on NeoForge. */
val clothConfigModId: String
	get() = when (val platform = APlatform.platform)
	{
		"fabric" -> "cloth-config"
		"neoforge" -> "cloth_config"
		else -> throw UnsupportedOperationException("Unsupported platform: $platform")
	}

/**
 * Whether Cloth Config is installed. Check this before using any of its classes, since it's optional even on
 * the client.
 */
val isClothConfigLoaded: Boolean get() = Platform.isModLoaded(clothConfigModId)
