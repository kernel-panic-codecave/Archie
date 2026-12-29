package net.kernelpanicsoft.archie

/** Tells which loader the game is running on. */
expect object APlatform
{
	/** The current mod loader's short id: `"fabric"` on Fabric, `"neoforge"` on NeoForge. */
	val platform: String
}