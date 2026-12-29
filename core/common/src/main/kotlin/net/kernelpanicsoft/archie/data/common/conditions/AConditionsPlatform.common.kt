package net.kernelpanicsoft.archie.data.common.conditions

import com.mojang.serialization.Codec
import com.mojang.serialization.MapCodec
import net.minecraft.resources.ResourceLocation

/** Connects [IACondition] to each loader's own conditions. */
expect object AConditionsPlatform
{
	/** Registers condition type keyed by [identifier], decodable with [codec]; backs [IACondition.register]. */
	fun register(identifier: ResourceLocation, codec: MapCodec<out IACondition>)

	/** The dispatch codec decoding any registered [IACondition]; backs [IACondition.CODEC]. */
	fun codec(): Codec<IACondition>
}
