package net.kernelpanicsoft.archie.data.platform

/** Tells whether the game was started to generate data, by the `runDatagen` Gradle tasks. */
expect object ADataGeneratorPlatform
{
	val isDataGen: Boolean
}