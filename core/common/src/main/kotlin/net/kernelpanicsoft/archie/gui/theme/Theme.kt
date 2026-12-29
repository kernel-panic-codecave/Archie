package net.kernelpanicsoft.archie.gui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import net.kernelpanicsoft.archie.Archie
import net.kernelpanicsoft.archie.resourcepacks.SerializationReloadListener
import net.kernelpanicsoft.archie.serialization.SerializationManager
import net.kernelpanicsoft.archie.gui.layer.LocalLayerManagerOrNull
import net.kernelpanicsoft.archie.gui.util.KColor
import net.kernelpanicsoft.archie.util.div
import net.kernelpanicsoft.archie.util.rem
import net.minecraft.resources.ResourceLocation
import net.minecraft.server.packs.resources.PreparableReloadListener
import net.minecraft.server.packs.resources.ResourceManager
import net.minecraft.util.profiling.ProfilerFiller

/** The variants that Archie's themes have. */
object ThemeVariants {
    /** The default (light) theme variant. */
    const val DEFAULT = ""
    /** The dark theme variant. */
    const val DARK = "dark"
}

/**
 * The variants a theme has, read from a `.theme.json` file in a resource pack.
 *
 * @property variants the variants the theme has
 * @property defaultVariant the one used if a variant it doesn't have is asked for
 * @property aliases other names for variants, such as `"night"` for `"dark"`
 */
@Serializable
data class ThemeManifest(
    val variants: Set<String> = setOf(ThemeVariants.DEFAULT),
    @SerialName("default_variant") val defaultVariant: String = ThemeVariants.DEFAULT,
    val aliases: Map<String, String> = emptyMap(),
)

/** Loads [ThemeManifest]s, the `.theme.json` files in the `archie_themes` folder of resource packs. */
class ThemeManifestResourceListener :
    SerializationReloadListener<ThemeManifest>(
        format = SerializationManager.json,
        serializer = ThemeManifest.serializer(),
        directory = "archie_themes",
        fileExtension = ".theme.json",
    ),
    PreparableReloadListener {

    companion object {
        internal val MANIFESTS = mutableMapOf<ResourceLocation, ThemeManifest>()

        /**
         * The variant to use for [requestedMode], after looking up aliases and falling back to the default. A theme without a
         * manifest gets [requestedMode] as it is.
         */
        fun resolveMode(namespace: String, type: String, requestedMode: String): String {
            val key = ResourceLocation.fromNamespaceAndPath(namespace, type.ifEmpty { "default" })
            val manifest = MANIFESTS[key] ?: return requestedMode
            val canonical = manifest.aliases[requestedMode] ?: requestedMode
            return if (canonical in manifest.variants) canonical else manifest.defaultVariant
        }
    }

    /** Replaces the registered [MANIFESTS] with the newly loaded [prepared] set. */
    override fun apply(
        prepared: Map<ResourceLocation, ThemeManifest>,
        resourceManager: ResourceManager,
        profiler: ProfilerFiller,
    ) {
        MANIFESTS.clear()
        MANIFESTS.putAll(prepared)
    }
}

/**
 * The theme used by the widgets below a [Theme].
 *
 * @property mode the variant, such as [ThemeVariants.DARK], or empty for the default
 * @property type the theme, `"java"` or `"bedrock"` for Archie's own
 * @property darkTextColor the colour of text on light backgrounds
 * @property lightTextColor the colour of text on dark backgrounds
 * @property namespace the namespace the theme's files are in
 */
@Immutable
data class ThemeData(
    val mode: String,
    val type: String,
    val darkTextColor: KColor,
    val lightTextColor: KColor,
    val namespace: String = Archie.MOD_ID,
) {
    val resolvedMode: String
        get() = ThemeManifestResourceListener.resolveMode(namespace, type, mode)

    /** How this theme draws one kind of widget, such as `"button"` or `"slot"`. */
    fun getComposableTheme(composable: String): ComposableTheme {
        val mode = resolvedMode
        if (mode.isNotEmpty()) {
            val globalVariantLocation = composableThemeLocation(namespace, type, mode, composable)
            ThemeResourceListener.COMPOSABLES[globalVariantLocation]?.let { return it }
        }
        return ComposableTheme[composableThemeLocation(namespace, type, composable)]
    }
}

/** Provides the current [ThemeData] to composables in the tree. */
val LocalTheme = compositionLocalOf { ThemeData(ThemeVariants.DEFAULT, "java", KColor.DARK_GRAY, KColor.WHITE, Archie.MOD_ID) }

/** Where a widget's theme is loaded from, for example `archie:java/button`. [type] is left out if it's empty. */
@Suppress("NOTHING_TO_INLINE")
inline fun composableThemeLocation(
    namespace: String,
    type: String,
    composable: String,
): ResourceLocation = if (type.isNotEmpty()) namespace % type / composable else namespace % composable

/**
 * Where a widget's theme is loaded from for a variant, for example `archie:java/dark/button`. [type] and [mode] are left
 * out if they're empty.
 */
@Suppress("NOTHING_TO_INLINE")
inline fun composableThemeLocation(
    namespace: String,
    type: String,
    mode: String,
    composable: String,
): ResourceLocation {
    var ret = namespace % composable
    if (mode.isNotEmpty()) ret = mode / ret
    if (type.isNotEmpty()) ret = type / ret
    return ret
}

/**
 * Sets the theme for the widgets in [content].
 *
 * @param mode the variant, or empty for the default
 * @param type the theme, `"java"` or `"bedrock"` for Archie's own
 * @param namespace the namespace the theme's files are in
 */
@Composable
fun Theme(
    mode: String = ThemeVariants.DEFAULT,
    type: String = "java",
    darkTextColor: KColor = KColor.DARK_GRAY,
    lightTextColor: KColor = KColor.WHITE,
    namespace: String = Archie.MOD_ID,
    content: @Composable () -> Unit,
) = Theme(ThemeData(mode, type, darkTextColor, lightTextColor, namespace), content)

/** Sets the theme for the widgets in [content]. Modals and other layers opened from it get the same theme. */
@Composable
fun Theme(data: ThemeData, content: @Composable () -> Unit) {
    val layers = LocalLayerManagerOrNull.current
    if (layers != null) {
        DisposableEffect(data) {
            layers.themeStack.add(data)
            onDispose { layers.themeStack.remove(data) }
        }
    }
    CompositionLocalProvider(LocalTheme provides data) { content() }
}
