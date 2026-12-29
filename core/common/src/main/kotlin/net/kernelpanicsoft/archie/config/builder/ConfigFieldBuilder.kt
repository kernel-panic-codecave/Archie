package net.kernelpanicsoft.archie.config.builder

import me.shedaniel.clothconfig2.impl.builders.AbstractFieldBuilder
import net.kernelpanicsoft.archie.config.entry.ConfigSpecEntry
import net.minecraft.client.gui.screens.Screen
import net.minecraft.network.chat.Component
import java.util.*
import kotlin.jvm.optionals.getOrNull

/** Builds a [ConfigSpecEntry], a row with an "Edit" button that opens the screen made by [openScreen]. */
class ConfigFieldBuilder<T : Any>(
	resetButtonKey: Component,
	fieldNameKey: Component,
	private val value: T,
	private val openScreen: (Screen) -> Screen,
) : AbstractFieldBuilder<T, ConfigSpecEntry<T>, ConfigFieldBuilder<T>>(
	resetButtonKey, fieldNameKey
)
{
	var buttonText: Component = Component.literal("Edit")
	var requiresRestart: Boolean = false

	override fun build(): ConfigSpecEntry<T>
	{
		val entry = ConfigSpecEntry(
			fieldNameKey,
			buttonText,
			value,
			requiresRestart,
			openScreen,
		)
		entry.setErrorSupplier {
			Optional.ofNullable(errorSupplier?.apply(entry.value)?.getOrNull())
		}
		return finishBuilding(entry)
	}
}