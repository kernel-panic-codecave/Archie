package net.kernelpanicsoft.archie.gui.compat

import dev.emi.emi.api.EmiEntrypoint

/**
 * [ArchieEmiExclusions] with the annotation that EMI looks for on NeoForge.
 *
 * It can't be on [ArchieEmiExclusions] itself: Fabric creates that one as an entrypoint, and crashes when it reads the
 * annotation.
 */
@EmiEntrypoint
class ArchieNeoForgeEmiEntrypoint : ArchieEmiExclusions()
