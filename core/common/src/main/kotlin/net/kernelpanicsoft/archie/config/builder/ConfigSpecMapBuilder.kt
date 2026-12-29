package net.kernelpanicsoft.archie.config.builder

import me.shedaniel.clothconfig2.api.ConfigEntryBuilder
import me.shedaniel.clothconfig2.gui.entries.MultiElementListEntry
import me.shedaniel.clothconfig2.gui.entries.NestedListListEntry
import me.shedaniel.clothconfig2.impl.builders.AbstractFieldBuilder
import net.kernelpanicsoft.archie.config.ConfigSpec
import net.kernelpanicsoft.archie.config.entry.ConfigSpecEntry
import net.kernelpanicsoft.archie.util.MutableEntry
import net.minecraft.network.chat.Component

/**
 * Builds the list of a [ConfigSpecMap][net.kernelpanicsoft.archie.config.ConfigSpecMap]. Each row has a
 * key and an "Edit" button. The key only names new entries: changing an existing one doesn't rename its
 * file.
 */
class ConfigSpecMapBuilder<T : ConfigSpec>(
	resetButtonKey: Component,
	fieldNameKey: Component,
	value: Map<String, T>,
	private val scratchFactory: () -> T,
) : MapFieldBuilder<T, ConfigSpecEntry<T>, ConfigSpecMapBuilder<T>>(
	resetButtonKey, fieldNameKey, value
)
{
	override fun valueFactory(): T = scratchFactory.invoke()

	override fun ConfigEntryBuilder.valueBuilder(
		title: Component,
		value: T,
		list: NestedListListEntry<MutableEntry<String, T>, MultiElementListEntry<MutableEntry<String, T>>>
	): AbstractFieldBuilder<T, ConfigSpecEntry<T>, *> = startConfigField(title, value)
}
