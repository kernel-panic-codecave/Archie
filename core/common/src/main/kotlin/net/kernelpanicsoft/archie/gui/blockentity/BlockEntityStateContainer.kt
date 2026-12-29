package net.kernelpanicsoft.archie.gui.blockentity

import kotlinx.serialization.InternalSerializationApi
import kotlinx.serialization.KSerializer
import kotlinx.serialization.serializerOrNull
import net.kernelpanicsoft.archie.config.toSnakeCase
import net.kernelpanicsoft.archie.serialization.SerializationManager
import net.kernelpanicsoft.archie.serialization.Sync
import net.minecraft.core.BlockPos
import net.minecraft.world.level.block.entity.BlockEntity
import kotlin.reflect.KClass
import kotlin.reflect.full.hasAnnotation
import kotlin.reflect.full.memberProperties
import kotlin.reflect.full.safeCast
import kotlin.reflect.jvm.isAccessible

/**
 * Keeps track of which synced fields of a block entity have changed since they were last sent.
 * Fields go by the snake_case name they're saved under.
 *
 * @param blockEntity the block entity to track
 */
class BlockEntityStateContainer(
    val blockEntity: BlockEntity,
) {
    /** The block entity's position. */
    val pos: BlockPos get() = blockEntity.blockPos

    /** The last known value of each field. */
    private val propertyValues = mutableMapOf<String, Any?>()

    /** The serializer of each field that can be sent. */
    internal val propertySerializers = mutableMapOf<String, KSerializer<out Any>>()

    @Suppress("UNCHECKED_CAST")
    private fun <T> anySerializer(serializer: KSerializer<T>): KSerializer<out Any> = serializer as KSerializer<out Any>

    /**
     * The serializer for [propertyName], or `null` if its type has none, as with nested holders. Those
     * fields are tracked but not sent.
     */
    @Suppress("UNCHECKED_CAST")
    private fun packetSerializer(propertyName: String): KSerializer<Any>? =
        propertySerializers[propertyName] as? KSerializer<Any>

    init {
        blockEntity::class.memberProperties.forEach { property ->
            if (property.hasAnnotation<Sync>())
            {
                property.isAccessible = true
                SerializationManager.module.serializerOrNull(property.returnType)?.let { serializer ->
                    propertySerializers[property.name.toSnakeCase()] = anySerializer(serializer)
                }
            }
        }
    }

    /** Fields that have changed since the last sync. */
    private val dirtyProperties = mutableSetOf<String>()

    /** The server tick of the last sync. */
    var lastSyncTick: Long = 0

    /** Whether any field has changed since the last sync. */
    val isDirty: Boolean get() = dirtyProperties.isNotEmpty()

    /**
     * Records a new value and marks the field as changed if it's different.
     *
     * @return whether it was
     */
    fun <T> updateProperty(propertyName: String, value: T?): Boolean {

        val oldValue = propertyValues[propertyName]
        // Storages change in place, so getting the same object again means its contents changed.
        // Comparing it with itself would never show that.
        val changed = if (oldValue === value) oldValue != null else oldValue != value
        if (changed) {
            propertyValues[propertyName] = value
            dirtyProperties.add(propertyName)
        }
        return changed
    }

    /**
     * Sets the serializer for [propertyName] unless it already has one. Needed for types the `init` block
     * can't find one for.
     */
    fun <T> setPropertySerializer(propertyName: String, serializer: KSerializer<T>) {
        propertySerializers.putIfAbsent(propertyName, anySerializer(serializer))
    }

    /** The last known value of [propertyName], or `null` if there is none. */
    fun getProperty(propertyName: String): Any? = propertyValues[propertyName]

    /** The last known value of [propertyName], or `null` if there is none or it isn't a [type]. */
    fun <T : Any> getProperty(propertyName: String, type: KClass<T>): T? =
        type.safeCast(propertyValues[propertyName])

    /**
     * A packet with every changed field, or `null` if there's nothing to send.
     *
     * @param serverTick the current server tick
     */
    fun generatePacket(serverTick: Long): BlockEntityStatePacket? {
        if (dirtyProperties.isEmpty()) return null

        // Fields without a serializer can't be sent, see packetSerializer.
        val updates = dirtyProperties.mapNotNull { propertyName ->
            val serializer = packetSerializer(propertyName) ?: return@mapNotNull null
            propertyName to propertyValues[propertyName].toSerializedValue(serializer)
        }.toMap()
        if (updates.isEmpty()) return null

        return BlockEntityStatePacket(
            pos = pos,
            updates = updates,
            timestamp = serverTick,
        )
    }

    /**
     * Marks every field as sent.
     *
     * @param serverTick the current server tick
     */
    fun clearDirty(serverTick: Long) {
        dirtyProperties.clear()
        lastSyncTick = serverTick
    }

    /**
     * Reads every [Sync][net.kernelpanicsoft.archie.serialization.Sync] field from the block entity, to
     * pick up values from before this container existed. A field whose getter throws is skipped.
     */
    fun captureCurrentValues() {
        blockEntity::class.memberProperties.forEach { property ->
            if (!property.hasAnnotation<Sync>()) return@forEach
            property.isAccessible = true
            runCatching { property.getter.call(blockEntity) }
                .onSuccess { value -> propertyValues[property.name.toSnakeCase()] = value }
        }
    }

    /**
     * Marks every field that can be sent as changed, so the next packet has all of them. For a player who
     * has just opened the screen.
     */
    fun markAllDirty() {
        // Without a serializer a field is never sent, so it would stay marked forever.
        dirtyProperties.addAll(propertyValues.keys.filter { propertySerializers.containsKey(it) })
    }

    /** Marks one field as changed, so that its value is sent again. */
    internal fun markDirty(propertyName: String) {
        if (propertyName in propertyValues) dirtyProperties.add(propertyName)
    }

    /** The names of the fields that have changed since the last sync. */
    fun getDirtyProperties(): Set<String> = dirtyProperties.toSet()

    /** The last known value of every field. */
    fun getAllProperties(): Map<String, Any?> = propertyValues.toMap()

    /** Forgets every value and change. */
    fun reset() {
        propertyValues.clear()
        dirtyProperties.clear()
        lastSyncTick = 0
    }
}
