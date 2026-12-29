package net.kernelpanicsoft.archie.config

import me.shedaniel.clothconfig2.api.ConfigBuilder
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.screens.Screen

/** Builds the config screen of a [ConfigSpec]. */
@Suppress("unused")
class ClientConfigSpec(internal var spec: ConfigSpec)
{
	/**
	 * Builds a screen with a tab for each enabled category.
	 *
	 * Saving writes the file, except for server configs. Those belong to the server, so the edit is sent
	 * there and applied if the server allows it. When this client is hosting the world, there's nothing to
	 * send: client and server share the same object, so it already has the edit. The host then writes the
	 * file and sends the new values to the other players.
	 */
	fun buildConfig(parent: Screen): Screen
	{
		return ConfigBuilder.create().apply {
			title = spec.title
			savingRunnable = Runnable {
				when (spec.type)
				{
					ConfigSpec.Type.COMMON,
					ConfigSpec.Type.CLIENT,
					ConfigSpec.Type.STARTUP -> spec.save()
					ConfigSpec.Type.SERVER -> when (val integrated = Minecraft.getInstance().singleplayerServer)
					{
						null -> spec.collectionSync?.invoke() ?: spec.channel.toServer(spec)
						else ->
						{
							spec.save()
							// An entry of a collection has no channel to send it on, see ConfigSpec.partOfCollection.
							if (!spec.partOfCollection) integrated.execute { spec.channel.toAllPlayers(spec) }
						}
					}
				}
			}
			spec.categoriesMap.values.forEach { value ->
				if (value.isEnabled)
				{
					val entryBuilder = entryBuilder()
					val category = getOrCreateCategory(value.title)

					value.client.buildRoot(category, entryBuilder)
				}
			}
			parentScreen = parent
		}.build()
	}

}