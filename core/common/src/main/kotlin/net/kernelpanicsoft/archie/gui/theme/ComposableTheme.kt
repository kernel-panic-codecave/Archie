package net.kernelpanicsoft.archie.gui.theme

import dev.architectury.registry.ReloadListenerRegistry
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import net.kernelpanicsoft.archie.Archie
import net.kernelpanicsoft.archie.gui.composables.theme.TextureStates
import net.kernelpanicsoft.archie.gui.layout.Size
import net.kernelpanicsoft.archie.gui.modifiers.Modifier
import net.kernelpanicsoft.archie.gui.modifiers.position.padding
import net.kernelpanicsoft.archie.gui.modifiers.sizeIn
import net.kernelpanicsoft.archie.resourcepacks.SerializationReloadListener
import net.kernelpanicsoft.archie.serialization.SerializationManager
import net.kernelpanicsoft.archie.serialization.serializers.SResourceLocation
import net.kernelpanicsoft.archie.util.div
import net.kernelpanicsoft.archie.util.plus
import net.minecraft.resources.ResourceLocation
import net.minecraft.server.packs.resources.PreparableReloadListener
import net.minecraft.server.packs.resources.ResourceManager
import net.minecraft.util.profiling.ProfilerFiller

/* ─────────────────────── Theme state data classes ─────────────────────── */

/** Sealed base for composable theme states rendered as sprites. */
@Serializable
sealed interface ThemeState {
    /** Resource location of the sprite atlas or source image. */
    val texture: SResourceLocation
    /** Full pixel size of the source image when UV rendering is used. */
    @SerialName("texture_size") val textureSize: Size
    /** Horizontal UV offset within the atlas. */
    val u: Int
    /** Vertical UV offset within the atlas. */
    val v: Int
}

/**
 * A part of a texture that is drawn at a fixed size.
 *
 * @property width the width it's drawn at
 * @property height the height it's drawn at
 * @property uWidth the width of the part
 * @property vHeight the height of the part
 */
@Serializable
data class SimpleThemeState(
    override val texture: SResourceLocation,
    @SerialName("texture_size") override val textureSize: Size,
    override val u: Int = 0,
    override val v: Int = 0,
    val width: Int,
    val height: Int,
    @SerialName("u_width")  val uWidth: Int,
    @SerialName("v_height") val vHeight: Int,
) : ThemeState

/** A map of state-name → [ThemeState] for a single variant of a composable. */
@Serializable
data class StatefulTheme(val states: Map<String, ThemeState>)

/**
 * The space between a widget's edges and its content.
 *
 * @property horizontal the space on the left and right
 * @property vertical the space at the top and bottom
 */
@Serializable
data class ThemePadding(
    val all: Int = 0,
    val horizontal: Int = 0,
    val vertical: Int = 0,
    val left: Int = 0,
    val right: Int = 0,
    val top: Int = 0,
    val bottom: Int = 0
)

/** Raw JSON shape of a theme file, deserialized as-is and resolved by [ThemeResourceListener] into a [ComposableTheme]. */
@Serializable
data class RawComposableTheme(
    val states: Map<String, RawThemeState> = emptyMap(),
    val variants: Map<String, Map<String, RawThemeState>> = emptyMap(),
    @SerialName("min_size") val minSize: Size? = null,
    @SerialName("content_padding") val contentPadding: ThemePadding? = null,
)

/** Raw JSON shape of a single theme state; fields left `null` inherit from the state's `"default"` entry. */
@Serializable
data class RawThemeState(
    val texture: String? = null,
    @SerialName("texture_size") val textureSize: Size? = null,
    val u: Int? = null,
    val v: Int? = null,
    val width: Int? = null,
    val height: Int? = null,
    @SerialName("u_width") val uWidthSnake: Int? = null,
    @SerialName("v_height") val vHeightSnake: Int? = null,
    val uWidth: Int? = null,
    val vHeight: Int? = null,
)

@Serializable
private data class GuiTextureMetadata(
    val gui: GuiMetadataSection? = null,
)

@Serializable
private data class GuiMetadataSection(
    val scaling: GuiScalingMetadata? = null,
)

@Serializable
private data class GuiScalingMetadata(
    val type: String? = null,
)

/**
 * How one kind of widget looks, such as buttons.
 *
 * @property isNineslice whether the texture is a nine-slice, as set in its `.mcmeta`. If not, the widget is at least as
 *   large as the texture.
 * @property states the look in each state. There's always a `"default"`.
 * @property variants the states of each other variant, such as `"dark"`
 * @property minSize the minimum size of the widget, or `null` for none beyond that of the texture
 * @property contentPadding the space around the widget's content
 */
@Serializable
data class ComposableTheme(
    val isNineslice: Boolean = false,
    val states: Map<String, ThemeState>,
    val variants: Map<String, StatefulTheme> = emptyMap(),
    val minSize: Size? = null,
    val contentPadding: ThemePadding? = null,
) {
    companion object {
        /**
         * The theme loaded from [loc].
         *
         * @throws IllegalStateException if there is none
         */
        operator fun get(loc: ResourceLocation): ComposableTheme =
            ThemeResourceListener.COMPOSABLES[loc]
                ?: throw IllegalStateException("No theme found for composable: $loc")
    }

    /**
     * Returns the [ThemeState] for [stateName] in [variantName], falling back to the base
     * state map and ultimately the `"default"` state.
     */
    @Suppress("NOTHING_TO_INLINE")
    inline fun getState(stateName: String, variantName: String): ThemeState =
        variants[variantName]?.states?.get(stateName)
            ?: states[stateName]
            ?: states[TextureStates.DEFAULT]!!

    /**
     * Returns `true` if [stateName] exists in [variantName] or the base state map.
     */
    @Suppress("NOTHING_TO_INLINE")
    inline fun hasState(stateName: String, variantName: String?): Boolean =
        (variantName?.let { variants[it] }?.states?.get(stateName) ?: states[stateName]) != null
}

/**
 * The minimum size for a widget with this theme: [ComposableTheme.minSize], or else the size of a texture that isn't a
 * nine-slice.
 *
 * @param ignoreMinSize leaves out [ComposableTheme.minSize], for widgets smaller than the theme expects. The size of the
 *   texture still applies, as it would be distorted.
 */
fun ComposableTheme.intrinsicSizeModifier(ignoreMinSize: Boolean = false): Modifier {
    if (!ignoreMinSize) minSize?.let { return Modifier.sizeIn(minWidth = it.width, minHeight = it.height) }
    if (isNineslice) return Modifier
    val default = states[TextureStates.DEFAULT] as SimpleThemeState
    return Modifier.sizeIn(minWidth = default.width, minHeight = default.height)
}

/** The padding for a widget with this theme, if it has any. */
fun ComposableTheme.contentPaddingModifier(): Modifier =
    contentPadding?.let {
        if (it.all != 0)
            Modifier.padding(all = it.all)
        else if (it.horizontal != 0 || it.vertical != 0)
            Modifier.padding(horizontal = it.horizontal, vertical = it.vertical)
        else if (it.left != 0 || it.right != 0 || it.top != 0 || it.bottom != 0)
            Modifier.padding(left = it.left, right = it.right, top = it.top, bottom = it.bottom)
        else
            Modifier
    } ?: Modifier

/* ─────────────────────── Reload listener ─────────────────────── */

/**
 * Loads [ComposableTheme]s from the `archie_themes` folder of resource packs:
 * ```json
 * {
 *   "states": {
 *     "default": {
 *       "texture": "archie:java/button",
 *       "texture_size": { "width": 64, "height": 64 },
 *       "width": 64,
 *       "height": 20
 *     },
 *     "focused": { "texture": "archie:java/button_highlighted" }
 *   },
 *   "min_size": { "width": 50, "height": 20 },
 *   "content_padding": { "horizontal": 4, "vertical": 2 }
 * }
 * ```
 */
class ThemeResourceListener :
    SerializationReloadListener<RawComposableTheme>(
        format = SerializationManager.json,
        serializer = RawComposableTheme.serializer(),
        directory = "archie_themes",
        fileExtension = ".json",
    ),
    PreparableReloadListener {

    companion object {
        /** All registered [ComposableTheme]s keyed by their [ResourceLocation]. */
        internal val COMPOSABLES = mutableMapOf<ResourceLocation, ComposableTheme>()
    }

    /** Excludes `*.theme.json` [ThemeManifest] files, which this listener does not parse. */
    override fun shouldLoadResource(fileLocation: ResourceLocation): Boolean =
        !fileLocation.path.endsWith(".theme.json")

    override fun apply(
        objs: Map<ResourceLocation, RawComposableTheme>,
        resourceManager: ResourceManager,
        profiler: ProfilerFiller,
    ) {
        COMPOSABLES.clear()
        for ((location, root) in objs) {
            if (location.path.endsWith(".theme")) continue
            try {
                val statesObj = root.states
                if (statesObj.isEmpty()) {
                    throw IllegalStateException("Theme must have a valid states object: $location")
                }
                val defaultObj = statesObj[TextureStates.DEFAULT]
                    ?: throw IllegalStateException("Theme must have a \"default\" state: $location")

                val defaultState = parseSimple(location, "default", defaultObj)

                val states = mutableMapOf<String, ThemeState>()
                for ((name, stateEl) in statesObj) {
                    states[name] = parseSimple(location, name, stateEl, defaultState)
                }

                val variants = mutableMapOf<String, StatefulTheme>()
                root.variants.forEach { (variantName, variantEl) ->
                    val vs = mutableMapOf<String, ThemeState>()
                    variantEl.forEach { (sName, sEl) ->
                        vs[sName] = parseSimple(location, sName, sEl, defaultState)
                    }
                    variants[variantName] = StatefulTheme(vs)
                }

                val isNineslice = resourceManager.isNineSliceTexture(defaultState.texture)
                COMPOSABLES[location] = ComposableTheme(isNineslice, states, variants, root.minSize, root.contentPadding)
                Archie.LOGGER.debug(
                    "Theme \"{}\" loaded ({} states, {} variants, nineslice={}, minSize={})",
                    location, states.size, variants.size, isNineslice, root.minSize,
                )
            } catch (e: Exception) {
                Archie.LOGGER.warn("Error processing theme at {}: {}", location, e.message, e)
            }
        }
    }

    private data class BaseFields(
        val texture: ResourceLocation,
        val textureSize: Size,
        val u: Int,
        val v: Int,
    )

    private fun baseFields(loc: ResourceLocation, name: String, el: RawThemeState, default: ThemeState?): BaseFields {
        val texture = el.texture?.let { ResourceLocation.parse(it) }
            ?: default?.texture
            ?: throw IllegalStateException("Missing texture for state \"$name\" in: $loc")
        val textureSize = el.textureSize
            ?: default?.textureSize
            ?: throw IllegalStateException("Missing texture_size for state \"$name\" in: $loc")
        return BaseFields(
            texture = texture,
            textureSize = textureSize,
            u = el.u ?: default?.u ?: 0,
            v = el.v ?: default?.v ?: 0,
        )
    }


    private fun parseSimple(loc: ResourceLocation, name: String, el: RawThemeState, default: SimpleThemeState? = null): SimpleThemeState {
        val base = baseFields(loc, name, el, default)
        val width  = el.width  ?: default?.width  ?: throw IllegalStateException("Missing width for state \"$name\" in: $loc")
        val height = el.height ?: default?.height ?: throw IllegalStateException("Missing height for state \"$name\" in: $loc")
        return SimpleThemeState(
            base.texture,
            base.textureSize,
            base.u,
            base.v,
            width, height,
            el.uWidthSnake ?: el.uWidth ?: default?.uWidth ?: width,
            el.vHeightSnake ?: el.vHeight ?: default?.vHeight ?: height,
        )
    }

    private fun ResourceManager.isNineSliceTexture(texture: ResourceLocation): Boolean {
        val candidates = if (texture.path.startsWith("textures/") && texture.path.endsWith(".png")) {
            listOf(texture + ".mcmeta")
        } else {
            listOf(
                "textures" / ("gui" / ("sprites" / texture)) + ".png.mcmeta",
                "textures" / texture + ".png.mcmeta",
            )
        }

        for (candidate in candidates) {
            val resource = getResource(candidate).orElse(null) ?: continue
            try {
                resource.openAsReader().use { reader ->
                    val metadata = SerializationManager.json.decodeFromString<GuiTextureMetadata>(reader.readText())
                    val type = metadata.gui?.scaling?.type
                    if (type == "nine_slice") return true
                }
            } catch (_: Exception) {
                // Ignore malformed metadata and continue trying other candidates.
            }
        }
        return false
    }
}
