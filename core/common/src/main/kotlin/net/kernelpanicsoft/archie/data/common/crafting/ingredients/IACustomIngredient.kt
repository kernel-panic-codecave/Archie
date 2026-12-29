package net.kernelpanicsoft.archie.data.common.crafting.ingredients

import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.crafting.Ingredient
import org.jetbrains.annotations.ApiStatus

/**
 * A recipe ingredient with rules of its own, which works on both loaders. Based on Fabric's API for them. Use
 * [vanilla] to turn it into an [Ingredient].
 *
 * @see IACustomIngredientSerializer
 */
interface IACustomIngredient
{
	/**
	 * Checks whether [stack] matches this ingredient. Must not modify [stack].
	 */
	fun test(stack: ItemStack): Boolean

	/**
	 * Items that match, shown by recipe viewers. Return at least one, or the ingredient counts as
	 * [empty][Ingredient.isEmpty], and preferably one stack for each item it accepts.
	 *
	 * The list doesn't have to be exact unless [requiresTesting] is `false`. The result is cached for you.
	 */
	val matchingStacks: MutableList<ItemStack>

	/**
	 * Whether [test] has to be called to know if a stack matches. Return `false` if only the item matters, not its
	 * components, and [matchingStacks] is complete.
	 */
	val requiresTesting: Boolean

	/**
	 * The serializer for this ingredient. Must have been registered via
	 * [IACustomIngredientSerializer.register].
	 */
	val serializer: IACustomIngredientSerializer<*>

	/** Converts this custom ingredient into a vanilla [Ingredient] behaving the same way. */
	@get:ApiStatus.NonExtendable
	val vanilla: Ingredient
		get()
		{
			return ACustomIngredientPlatform.vanillaOf(this)
		}
}
