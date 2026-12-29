package net.kernelpanicsoft.archie.gui.item

import kotlinx.serialization.KSerializer

/**
 * Gets told about [Sync][net.kernelpanicsoft.archie.serialization.Sync] fields stored on an item.
 * Implement it on the class that declares the fields, using a holder from
 * [NBTHolder.item][net.kernelpanicsoft.archie.serialization.NBTHolder.item].
 */
interface SyncedItemHolder
{
	/**
	 * Called once for each synced field when it's declared, before any change.
	 *
	 * @param name the name the field is saved under
	 * @param serializer reads and writes the field's type
	 */
	fun <T> registerSyncedProperty(name: String, serializer: KSerializer<T>) {}

	/**
	 * Called whenever a synced field is set.
	 *
	 * @param name the name the field is saved under
	 * @param serializer reads and writes the field's type
	 * @param value the new value
	 */
	fun <T> onSyncedPropertyChanged(name: String, serializer: KSerializer<T>, value: T)
}
