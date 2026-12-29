package net.kernelpanicsoft.archie.config

import net.minecraft.network.chat.Component
import kotlin.reflect.KClass
import kotlin.reflect.full.isSubclassOf

/**
 * A folder of configs. Declare it as an `object` nested in a [ConfigContainer] or another [ConfigGroup]:
 * ```kotlin
 * object Config : ConfigContainer(MyMod.MOD) {
 *     object Gui : ConfigGroup(Component.literal("GUI")) {
 *         // Saved as config/mymod/gui/theme.json5
 *         object Theme : ConfigSpec.Client(MyMod.MOD) { ... }
 *     }
 * }
 * ```
 * Configs inside are saved in a folder named after the group's [id], and get a screen of their own.
 */
@Suppress("unused")
abstract class ConfigGroup(override val title: Component, override val id: String = title.string.toSnakeCase()) : ConfigNode
{
	/** Builds the group's screen. */
	internal val client by lazy { ClientConfigGroup(this) }

	/** Nested [ConfigNode]s declared inside this group. */
	val children: List<ConfigNode>
		get() = this::class.nestedClasses
			.filterIsInstance<KClass<out ConfigNode>>()
			.filter { it.isSubclassOf(ConfigNode::class) }
			.mapNotNull { klass -> klass.objectInstance }
}
