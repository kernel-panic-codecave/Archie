package net.kernelpanicsoft.archie.gui.compat

import me.shedaniel.rei.forge.REIPluginClient

/**
 * Carries REI's own discovery annotation on a NeoForge-only subclass, for the reason
 * [ArchieNeoForgeEmiEntrypoint] documents: a loader-specific marker on the shared class is read by
 * the *other* loader's entrypoint construction too, and one of them will choke on it.
 */
@REIPluginClient
class ArchieNeoForgeReiEntrypoint : ArchieReiExclusions()
