package net.kernelpanicsoft.archie.serialization

import com.google.gson.JsonParser
import com.mojang.serialization.Codec
import com.mojang.serialization.DynamicOps
import com.mojang.serialization.JsonOps
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.cbor.Cbor
import kotlinx.serialization.cbor.CborDecoder
import kotlinx.serialization.cbor.CborEncoder
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonEncoder
import kotlinx.serialization.modules.SerializersModule
import kotlinx.serialization.modules.SerializersModuleBuilder
import kotlinx.serialization.modules.overwriteWith
import net.benwoodworth.knbt.*
import net.kernelpanicsoft.archie.serialization.SerializationManager.SerializationManagerBuilder.DynamicOpRegistryBuilder
import net.kernelpanicsoft.archie.serialization.SerializationManager.SerializationManagerBuilder.SerializerRegistryBuilder
import net.kernelpanicsoft.archie.serialization.serializers.BuiltInSerializersModule
import net.kernelpanicsoft.archie.serialization.serializers.MinecraftSerializersModule
import net.minecraft.nbt.NbtOps
import net.minecraft.nbt.Tag
import net.minecraft.resources.DelegatingOps
import kotlin.reflect.KClass
import com.google.gson.JsonElement as GsonElement

internal typealias EncodeDynamicOp<T> = (input: Any, strategy: KSerializer<Any>) -> T
internal typealias DecodeDynamicOp<T> = (input: T, strategy: KSerializer<Any>) -> Any

internal typealias EncodeSerializer<T> = (T, Codec<Any>, Any) -> Unit
internal typealias DecodeSerializer<T> = (T, Codec<Any>) -> Any

/**
 * The formats Archie serializes with, and the serializers they share. Common Minecraft types already
 * have one. To add your own, include a module when your mod starts:
 * ```kotlin
 * val myModule = SerializersModule {
 *     contextual(MyClass::class, MyClassSerializer)
 * }
 *
 * SerializationManager {
 *     module { include(myModule) }
 * }
 * ```
 * Fields of that type then only need `@Contextual`:
 * ```kotlin
 * @Serializable
 * data class MyData(@Contextual val field: MyClass)
 * ```
 * If a type already has a serializer, the one added last is used.
 */
@OptIn(ExperimentalSerializationApi::class)
object SerializationManager {
	private var sharedModule: SerializersModule = SerializersModule {
		include(MinecraftSerializersModule)
		include(BuiltInSerializersModule)
	}

	private fun createCbor() = Cbor { serializersModule = sharedModule }
	private fun createJson() = Json {
		ignoreUnknownKeys = true
		explicitNulls = false
		serializersModule = sharedModule
	}

	private fun createNbt() = Nbt {
		variant = NbtVariant.Java
		compression = NbtCompression.None
		serializersModule = sharedModule
	}

	/**
	 * The serializers shared by [cbor], [json] and [nbt]. Use `module.serializer<T>()` to look one up. The
	 * top-level `serializer<T>()` doesn't know about the serializers registered here.
	 */
	val module: SerializersModule get() = sharedModule

	/** CBOR, used for packets. Replaced when serializers are added, so don't keep a reference to it. */
	var cbor: Cbor = createCbor()
		private set
	/**
	 * JSON, ignoring unknown keys and leaving out nulls. Replaced when serializers are added, so don't keep
	 * a reference to it.
	 */
	var json: Json = createJson()
		private set
	/**
	 * NBT, in Java edition's format and uncompressed. Replaced when serializers are added, so don't keep a
	 * reference to it.
	 */
	var nbt: Nbt = createNbt()
		private set

	// Safe for concurrent use, since mods can register while others are loading.
	private val ops: MutableMap<DynamicOps<*>, DynamicOpRegistryBuilder.Operation<Any>> =
		java.util.concurrent.ConcurrentHashMap()
	internal val serializers: MutableList<SerializerRegistryBuilder.Registry> =
		java.util.concurrent.CopyOnWriteArrayList()

	private fun rebuild() {
		cbor = createCbor()
		json = createJson()
		nbt = createNbt()
	}

	/** Adds the serializers in [module], replacing any there already are for the same types. */
	infix fun overwriteWith(module: SerializersModule) {
		sharedModule = sharedModule overwriteWith module
		rebuild()
	}

	/** The functions registered for [op], or `null` if there are none. */
	operator fun get(op: DynamicOps<*>): DynamicOpRegistryBuilder.Operation<Any>?
	{
		if (op is DelegatingOps<*>) {
			return get(op.delegate)
		}
		return ops[op]
	}

	/** The serializer registered for [encoder]'s format, or `null` if there is none. */
	operator fun get(encoder: Encoder) = serializers.find { it.operation.encoder.isInstance(encoder) }

	/** The serializer registered for [decoder]'s format, or `null` if there is none. */
	operator fun get(decoder: Decoder) = serializers.find { it.operation.decoder.isInstance(decoder) }

	/** Adds serializers and formats. */
	operator fun invoke(block: SerializationManagerBuilder.() -> Unit) {
		SerializationManagerBuilder().block()
		rebuild()
	}

	class SerializationManagerBuilder {
		/** Adds serializers, replacing any there already are for the same types. */
		fun module(block: SerializersModuleBuilder.() -> Unit) {
			sharedModule = sharedModule.overwriteWith(SerializersModule { block() })
		}

		/**
		 * Lets codecs made with [KSerializer.codec] work with another [DynamicOps].
		 * ```kotlin
		 * registerDynamicOp(JsonOps.INSTANCE) {
		 *     encode { input, strategy -> json.encodeToJsonElement(strategy, input).toGson }
		 *     decode { input, strategy -> json.decodeFromJsonElement(strategy, (input as GsonElement).toKson) }
		 * }
		 * ```
		 *
		 * @param op the ops to support
		 * @param block sets how to encode and decode. Both are required.
		 */
		@Suppress("UNCHECKED_CAST")
		fun <T : Any> registerDynamicOp(
			op: DynamicOps<T>,
			block: DynamicOpRegistryBuilder<T>.() -> Unit
		) {
			val builder = DynamicOpRegistryBuilder<T>().apply(block)

			ops[op] = builder.build() as DynamicOpRegistryBuilder.Operation<Any>
		}

		/**
		 * Lets serializers made with [Codec.kSerializer] work with another format. A codec can't write to an
		 * [Encoder] itself, so the value goes through a tree type such as [JsonElement].
		 * ```kotlin
		 * registerSerializer(JsonElement.serializer().descriptor) {
		 *     encode(JsonEncoder::class) { encoder, codec, input ->
		 *         encoder.encodeJsonElement(codec.encodeStart(KOps.Json, input).orThrow)
		 *     }
		 *     decode(JsonDecoder::class) { decoder, codec ->
		 *         codec.parse(KOps.Json, decoder.decodeJsonElement()).orThrow
		 *     }
		 * }
		 * ```
		 *
		 * @param descriptor the descriptor of the tree type
		 * @param name the element's name in the [CodecSerializer]'s descriptor
		 * @param block sets how to encode and decode. Both are required.
		 */
		fun registerSerializer(
			descriptor: SerialDescriptor,
			name: String? = null,
			block: SerializerRegistryBuilder.() -> Unit
		) {
			val builder = SerializerRegistryBuilder().apply(block)

			serializers.add(
				SerializerRegistryBuilder.Registry(
					descriptor,
					name,
					builder.build()
				)
			)
		}

		class DynamicOpRegistryBuilder<T> {
			data class Operation<T>(
				val encode: EncodeDynamicOp<T>,
				val decode: DecodeDynamicOp<T>
			)

			private var encode: EncodeDynamicOp<T>? = null
			private var decode: DecodeDynamicOp<T>? = null

			/** Sets how a value is turned into a [T]. */
			fun encode(block: EncodeDynamicOp<T>) {
				encode = block
			}

			/** Sets how a [T] is turned back into a value. */
			fun decode(block: DecodeDynamicOp<T>) {
				decode = block
			}

			internal fun build(): Operation<T> {
				requireNotNull(encode) { "Encode function must be provided before building the operation. Call `encode { ... }` to set it." }
				requireNotNull(decode) { "Decode function must be provided before building the operation. Call `decode { ... }` to set it." }

				return Operation<T>(encode!!, decode!!)
			}
		}

		class SerializerRegistryBuilder {
			data class Registry(
				val descriptor: SerialDescriptor,
				val name: String? = null,
				val operation: Operation
			)

			data class Operation(
				val encoder: KClass<out Encoder>,
				val decoder: KClass<out Decoder>,
				val encode: EncodeSerializer<Any>,
				val decode: DecodeSerializer<Any>
			)

			private var encoder: KClass<out Encoder>? = null
			private var encode: EncodeSerializer<Any>? = null

			private var decoder: KClass<out Decoder>? = null
			private var decode: DecodeSerializer<Any>? = null

			/** Sets how a value is written, and the type of [Encoder] this is for. */
			@Suppress("UNCHECKED_CAST")
			fun <T : Encoder> encode(enc: KClass<T>, block: EncodeSerializer<T>) {
				encoder = enc
				encode = block as EncodeSerializer<Any>
			}

			/** Sets how a value is read, and the type of [Decoder] this is for. */
			@Suppress("UNCHECKED_CAST")
			fun <T : Decoder> decode(dec: KClass<T>, block: DecodeSerializer<T>) {
				decoder = dec
				decode = block as DecodeSerializer<Any>
			}

			internal fun build(): Operation {
				requireNotNull(encoder) { "Encoder must be provided before building the operation. Call `encode(...) { ... }` to set it." }
				requireNotNull(encode) { "Encode function must be provided before building the operation. Call `encode(...) { ... }` to set it." }
				requireNotNull(decoder) { "Decoder must be provided before building the operation. Call `decode(...) { ... }` to set it." }
				requireNotNull(decode) { "Decode function must be provided before building the operation. Call `decode(...) { ... }` to set it." }

				return Operation(
					encoder!!,
					decoder!!,
					encode!!,
					decode!!
				)
			}
		}
	}

	init {
		SerializationManager {
			registerDynamicOp(JsonOps.INSTANCE) {
				encode { input, strategy -> json.encodeToJsonElement(strategy, input).toGson }
				decode { input, strategy ->
					require(input is GsonElement) { "Expected input of type JsonElement but received ${input.javaClass.simpleName}." }

					json.decodeFromJsonElement(strategy, input.toKson)
				}
			}

			registerDynamicOp(NbtOps.INSTANCE) {
				encode { input, strategy -> nbt.encodeToNbtTag(strategy, input).toMinecraft }
				decode { input, strategy ->
					require(input is Tag) { "Expected input of type Tag but received ${input.javaClass.simpleName}." }

					nbt.decodeFromNbtTag(
						strategy,
						input.fromMinecraft ?: throw IllegalStateException("Failed to convert a Minecraft Tag into a KNbtTag.")
					)
				}
			}

			registerSerializer(JsonElement.serializer().descriptor, name = "JsonElement") {
				encode(JsonEncoder::class) { encoder, codec, input ->
					encoder.encodeJsonElement(codec.encodeStart(KOps.Json, input).orThrow)
				}

				decode(JsonDecoder::class) { decoder, codec ->
					codec.parse(KOps.Json, decoder.decodeJsonElement()).orThrow
				}
			}

			registerSerializer(NbtTag.serializer().descriptor, name = "NbtTag") {
				encode(NbtEncoder::class) { encoder, codec, input ->
					encoder.encodeNbtTag(codec.encodeStart(KOps.Nbt, input).orThrow)
				}

				decode(NbtDecoder::class) { decoder, codec ->
					codec.parse(KOps.Nbt, decoder.decodeNbtTag()).orThrow
				}
			}

			registerSerializer(String.serializer().descriptor, name = "CborElement") {
				encode(CborEncoder::class) { encoder, codec, input ->
					encoder.encodeString(codec.encodeStart(JsonOps.INSTANCE, input).orThrow.toString())
				}

				decode(CborDecoder::class) { decoder, codec ->
					val str = decoder.decodeString()
					codec.parse(JsonOps.INSTANCE, JsonParser.parseString(str)).orThrow
				}
			}
		}
	}
}