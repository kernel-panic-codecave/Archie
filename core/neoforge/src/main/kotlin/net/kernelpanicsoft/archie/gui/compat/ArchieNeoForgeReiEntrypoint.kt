package net.kernelpanicsoft.archie.gui.compat

import me.shedaniel.rei.forge.REIPluginClient

/**
 * [ArchieReiExclusions] with the annotation that REI looks for on NeoForge. A class of its own for the same reason as
 * [ArchieNeoForgeEmiEntrypoint].
 */
@REIPluginClient
class ArchieNeoForgeReiEntrypoint : ArchieReiExclusions()
