package net.kernelpanicsoft.archie.gui.compat

import dev.emi.emi.api.EmiEntrypoint

/**
 * Carries [EmiEntrypoint] - what NeoForge's annotation scanning looks for - on a trivial subclass
 * rather than on [ArchieEmiExclusions] itself.
 *
 * The annotation cannot go on the shared class: Fabric Loader's Kotlin-reflection path eagerly reads
 * every annotation on a class it is about to construct as an entrypoint, and chokes on this
 * particular zero-member annotation type with `AnnotationFormatError: Attempt to create proxy for a
 * non-annotation type` - breaking Fabric's own, unrelated `emi` entrypoint. Keeping the marker on a
 * NeoForge-only subclass keeps both loaders happy, and all the real logic in one place.
 */
@EmiEntrypoint
class ArchieNeoForgeEmiEntrypoint : ArchieEmiExclusions()
