package net.kernelpanicsoft.archie.config

import dev.architectury.utils.GameInstance
import me.shedaniel.clothconfig2.api.AbstractConfigListEntry
import me.shedaniel.clothconfig2.api.ConfigBuilder
import me.shedaniel.clothconfig2.api.ConfigEntryBuilder
import net.kernelpanicsoft.archie.config.builder.startConfigSpecList
import net.kernelpanicsoft.archie.config.builder.startConfigSpecMap
import net.kernelpanicsoft.archie.config.builder.startScreenField
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.components.Button
import net.minecraft.client.gui.screens.Screen
import net.minecraft.network.chat.Component
import java.util.function.Consumer

/**
 * Whether to show this in the config screen. Server configs and synchronized collections are only shown in
 * a world, and a group only if something in it is.
 *
 * @param isWorld whether the player is in a world
 */
internal fun ConfigNode.isVisible(isWorld: Boolean): Boolean = when (this)
{
	is ConfigSpec -> type != ConfigSpec.Type.SERVER || isWorld
	is ConfigGroup -> children.any { it.isVisible(isWorld) }
	is ConfigSpecCollection<*> -> !synchronized || isWorld
}

/** The screen opened by this node's "Edit" button. Collections don't have one, see [buildCollectionEntry]. */
internal fun ConfigNode.buildScreen(parent: Screen): Screen = when (this)
{
	is ConfigSpec -> client.buildConfig(parent)
	is ConfigGroup -> client.buildGroupScreen(parent)
	is ConfigSpecCollection<*> -> parent
}

/**
 * A list or map field for editing [collection], used in config screens and as a field of a [DataSpec].
 * Entries of a synchronized collection can only be added and removed by the player hosting the world.
 */
internal fun <T : ConfigSpec> ConfigEntryBuilder.buildCollectionEntry(collection: ConfigSpecCollection<T>): AbstractConfigListEntry<*>
{
	val editable = !collection.synchronized || GameInstance.getServer() != null
	return when (collection)
	{
		is ConfigSpecList<T> -> startConfigSpecList(collection.title, collection.entries) { collection.createScratchEntry() }
			.apply {
				setInsertButtonEnabled(editable)
				setDeleteButtonEnabled(editable)
				saveConsumer = Consumer { collection.reconcile(it) }
			}
			.build()

		is ConfigSpecMap<T> -> startConfigSpecMap(collection.title, collection.entries) { collection.createScratchEntry() }
			.apply {
				setInsertButtonEnabled(editable)
				setDeleteButtonEnabled(editable)
				saveConsumer = Consumer { rows -> collection.reconcile(rows.map { it.value }) }
			}
			.build()
	}
}

/**
 * A screen with a row for each visible node in [children]. Returns that child's screen if there's only one
 * and it isn't a collection, and [parent] if there are none.
 */
internal fun buildNodeListScreen(screenTitle: Component, children: List<ConfigNode>, parent: Screen): Screen
{
	val isWorld = Minecraft.getInstance().level != null
	val visible = children.filter { it.isVisible(isWorld) }
	if (visible.isEmpty()) return parent
	val onlyChild = visible.singleOrNull()
	if (onlyChild != null && onlyChild !is ConfigSpecCollection<*>) return onlyChild.buildScreen(parent)
	return ConfigBuilder.create().apply {
		title = screenTitle
		val category = getOrCreateCategory(screenTitle)
		val entryBuilder = entryBuilder()
		visible.forEach { node ->
			category.addEntry(
				when (node)
				{
					is ConfigSpecCollection<*> -> entryBuilder.buildCollectionEntry(node)
					else -> entryBuilder.startScreenField(node.title, node) { s -> node.buildScreen(s) }.build()
				}
			)
		}
		setFallbackCategory(category)
		parentScreen = parent
		setAfterInitConsumer { configScreen ->
			configScreen.removeWidget(configScreen.children().first { it is Button && it.message == Component.empty() })
		}
	}.build()
}
