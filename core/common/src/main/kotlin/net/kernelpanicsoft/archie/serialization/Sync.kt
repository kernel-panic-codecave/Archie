package net.kernelpanicsoft.archie.serialization

/**
 * Sends an [NBTHolder] field to clients when it changes. Works on fields of a
 * [NBTBlockEntity][net.kernelpanicsoft.archie.block.entity.NBTBlockEntity] or an item menu, and screens
 * read them with [observeProperty][net.kernelpanicsoft.archie.gui.blockentity.observeProperty] or
 * [observeItemProperty][net.kernelpanicsoft.archie.gui.item.observeItemProperty].
 */
@Target(AnnotationTarget.PROPERTY)
annotation class Sync
