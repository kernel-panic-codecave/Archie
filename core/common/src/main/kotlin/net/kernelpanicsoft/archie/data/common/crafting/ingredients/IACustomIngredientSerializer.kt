package net.kernelpanicsoft.archie.data.common.crafting.ingredients

import com.mojang.serialization.MapCodec
import net.minecraft.network.RegistryFriendlyByteBuf
import net.minecraft.network.codec.StreamCodec
import net.minecraft.resources.ResourceLocation
import net.minecraft.world.item.crafting.Ingredient


/** Reads and writes a type of [IACustomIngredient]. It has to be registered with [register]. */
interface IACustomIngredientSerializer<T : IACustomIngredient>
{
	/** The id used for this type in recipe files. */
	val identifier: ResourceLocation

	/**
	 * Reads and writes the ingredient in recipe files.
	 *
	 * @param allowEmpty whether an ingredient that matches nothing is allowed
	 */
	fun getCodec(allowEmpty: Boolean): MapCodec<T>

	/** Reads and writes the ingredient in packets. */
	val packetCodec: StreamCodec<RegistryFriendlyByteBuf, T>

	companion object
	{
		/**
		 * Registers a type of ingredient.
		 *
		 * @throws IllegalArgumentException if its id is already registered
		 */
		fun <T : IACustomIngredient> register(serializer: IACustomIngredientSerializer<T>)
		{
			return ACustomIngredientSerializerPlatform.register(serializer)
		}
	}
}