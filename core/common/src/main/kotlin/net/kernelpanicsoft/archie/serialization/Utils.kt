@file:Suppress("FunctionName", "unused")
@file:OptIn(ExperimentalSerializationApi::class)

package net.kernelpanicsoft.archie.serialization

import com.google.gson.JsonParser
import com.mojang.datafixers.util.Pair
import com.mojang.serialization.Codec
import com.mojang.serialization.DataResult
import com.mojang.serialization.DynamicOps
import kotlinx.serialization.*
import kotlinx.serialization.builtins.ArraySerializer
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.SetSerializer
import kotlinx.serialization.descriptors.*
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonElement
import net.minecraft.network.FriendlyByteBuf
import net.minecraft.network.RegistryFriendlyByteBuf
import net.minecraft.network.codec.StreamCodec
import kotlin.reflect.KClass
import com.google.gson.JsonElement as GsonElement

/** Reads a value written with [write]. */
inline fun <reified T : Any> RegistryFriendlyByteBuf.read(): T = read(SerializationManager.module.serializer<T>())

/** Reads a value written with [write]. */
fun <T : Any> RegistryFriendlyByteBuf.read(serializer: KSerializer<T>): T =
	SerializationManager.cbor.decodeFromByteArray(serializer, readByteArray())

/** Writes [data] as CBOR. */
inline fun <reified T : Any> RegistryFriendlyByteBuf.write(data: T) = write(SerializationManager.module.serializer<T>(), data)

/** Writes [data] as CBOR. */
fun <T : Any> RegistryFriendlyByteBuf.write(serializer: KSerializer<T>, data: T): FriendlyByteBuf =
	writeByteArray(SerializationManager.cbor.encodeToByteArray(serializer, data))

/**
 * This codec as a serializer. It works with JSON, NBT and CBOR. Use
 * [registerSerializer][SerializationManager.SerializationManagerBuilder.registerSerializer] to add other
 * formats.
 */
val <T : Any> Codec<T>.kSerializer: KSerializer<T>
	get() = CodecSerializer(this)

/**
 * This serializer as a codec. It works with JSON and NBT ops, and throws
 * [UnsupportedOperationException] for any other [DynamicOps] that hasn't been added with
 * [registerDynamicOp][SerializationManager.SerializationManagerBuilder.registerDynamicOp].
 * ```kotlin
 * @Serializable
 * data class Settings(val name: String, val size: Int)
 *
 * val settingsCodec: Codec<Settings> = Settings.serializer().codec
 * ```
 */
val <T : Any> KSerializer<T>.codec: Codec<T>
	get() = SerializerCodec(this)

/** This serializer as a stream codec, writing CBOR. */
val <T : Any> KSerializer<T>.streamCodec: StreamCodec<RegistryFriendlyByteBuf, T>
	get() = StreamCodec.of<RegistryFriendlyByteBuf, T>(
		{ buffer, value -> buffer.write(this, value) },
		{ buffer -> buffer.read(this) }
	)

/** A descriptor that's only created when it's first used, so that types can refer to each other. */
@OptIn(SealedSerializationApi::class)
fun defer(deferred: () -> SerialDescriptor): SerialDescriptor = object : SerialDescriptor {

	private val original: SerialDescriptor by lazy(deferred)

	override val serialName: String
		get() = original.serialName
	override val kind: SerialKind
		get() = original.kind
	override val elementsCount: Int
		get() = original.elementsCount
	override val isInline: Boolean
		get() = original.isInline
	override val isNullable: Boolean
		get() = original.isNullable
	override val annotations: List<Annotation>
		get() = original.annotations

	override fun getElementName(index: Int): String = original.getElementName(index)
	override fun getElementIndex(name: String): Int = original.getElementIndex(name)
	override fun getElementAnnotations(index: Int): List<Annotation> = original.getElementAnnotations(index)
	override fun getElementDescriptor(index: Int): SerialDescriptor = original.getElementDescriptor(index)
	override fun isElementOptional(index: Int): Boolean = original.isElementOptional(index)
}

/** The codec behind [KSerializer.codec]. Extend it only if you need to change how it works. */
open class SerializerCodec<T : Any>(private val serializer: KSerializer<T>) : Codec<T> {
	@Suppress("UNCHECKED_CAST")
	override fun <V : Any> encode(input: T, ops: DynamicOps<V>, prefix: V): DataResult<V>
	{
		return tryOrThrow {
			val cod = SerializationManager[ops]
				?: throw UnsupportedOperationException("${ops::class.simpleName} is not a supported DynamicOps instance.")

			cod.encode(input, serializer as KSerializer<Any>) as V
		}
	}

	@Suppress("UNCHECKED_CAST")
	override fun <V : Any> decode(
		ops: DynamicOps<V>,
		input: V
	): DataResult<Pair<T, V>> {
		return tryOrThrow {
			val cod = SerializationManager[ops]
				?: throw UnsupportedOperationException("${ops::class.simpleName} is not a supported DynamicOps instance.")

			val value = cod.decode(input, serializer as KSerializer<Any>) as T

			Pair(value, input)
		}
	}
}

internal fun <T : Any> tryOrThrow(action: () -> T): DataResult<T> {
	return try {
		DataResult.success(action())
	} catch (err: Exception) {
		DataResult.error(err::message)
	}
}

/** The serializer behind [Codec.kSerializer]. Extend it only if you need to change how it works. */
@Suppress("UNCHECKED_CAST")
open class CodecSerializer<T>(private val codec: Codec<T>) : KSerializer<T> {
	@OptIn(InternalSerializationApi::class, ExperimentalSerializationApi::class)
	override val descriptor: SerialDescriptor = defer {
		buildSerialDescriptor("CodecSerializer", PolymorphicKind.SEALED) {
			SerializationManager.serializers.forEach {
				element(it.name ?: it.descriptor.serialName, defer { it.descriptor })
			}
		}
	}

	override fun serialize(encoder: Encoder, value: T) {
		val ser = SerializationManager[encoder]
			?: throw UnsupportedOperationException("${encoder::class.simpleName} is not a supported serializer type.")

		ser.operation.encode(encoder, codec as Codec<Any>, value as Any)
	}

	override fun deserialize(decoder: Decoder): T {
		val ser = SerializationManager[decoder]
			?: throw UnsupportedOperationException("${decoder::class.simpleName} is not a supported serializer type.")

		return ser.operation.decode(decoder, codec as Codec<Any>) as T
	}
}

/** This element as a Gson one. */
val JsonElement.toGson: GsonElement
	get() = JsonParser.parseString(this.toString())

/** This Gson element as a kotlinx.serialization one. */
val GsonElement.toKson: JsonElement
	get() = SerializationManager.json.parseToJsonElement(this.toString())

/** A serializer for arrays whose elements may refer back to the array's type. */
@ExperimentalSerializationApi
inline fun <reified T : Any, reified E : T> DeferredArraySerializer(elementSerializer: KSerializer<E>): KSerializer<Array<E>> =
	DeferredArraySerializer(T::class, elementSerializer)

/** A serializer for arrays whose elements may refer back to the array's type. */
@ExperimentalSerializationApi
fun <T : Any, E : T> DeferredArraySerializer(
	kClass: KClass<T>,
	elementSerializer: KSerializer<E>
): KSerializer<Array<E>> = object : KSerializer<Array<E>>
{
	private val surrogate by lazy { ArraySerializer(kClass, elementSerializer) }

	override val descriptor: SerialDescriptor = defer { surrogate.descriptor }

	override fun deserialize(decoder: Decoder): Array<E> = surrogate.deserialize(decoder)

	override fun serialize(encoder: Encoder, value: Array<E>) = surrogate.serialize(encoder, value)
}

/** A serializer for lists whose elements may refer back to the list's type. */
fun <T> DeferredListSerializer(elementSerializer: KSerializer<T>): KSerializer<List<T>> = object : KSerializer<List<T>>
{
	private val surrogate by lazy { ListSerializer(elementSerializer) }

	override val descriptor: SerialDescriptor = defer { surrogate.descriptor }

	override fun deserialize(decoder: Decoder): List<T> = surrogate.deserialize(decoder)

	override fun serialize(encoder: Encoder, value: List<T>) = surrogate.serialize(encoder, value)
}

/** A serializer for sets whose elements may refer back to the set's type. */
fun <T> DeferredSetSerializer(elementSerializer: KSerializer<T>): KSerializer<Set<T>> = object : KSerializer<Set<T>>
{
	private val surrogate by lazy { SetSerializer(elementSerializer) }

	override val descriptor: SerialDescriptor = defer { surrogate.descriptor }

	override fun deserialize(decoder: Decoder): Set<T> = surrogate.deserialize(decoder)

	override fun serialize(encoder: Encoder, value: Set<T>) = surrogate.serialize(encoder, value)
}

/** A serializer for maps whose keys or values may refer back to the map's type. */
fun <K, V> DeferredMapSerializer(
	keySerializer: KSerializer<K>,
	valueSerializer: KSerializer<V>
): KSerializer<Map<K, V>> = object : KSerializer<Map<K, V>>
{
	private val surrogate by lazy { MapSerializer(keySerializer, valueSerializer) }
	override val descriptor: SerialDescriptor = defer { surrogate.descriptor }

	override fun deserialize(decoder: Decoder): Map<K, V> = surrogate.deserialize(decoder)

	override fun serialize(encoder: Encoder, value: Map<K, V>) = surrogate.serialize(encoder, value)
}