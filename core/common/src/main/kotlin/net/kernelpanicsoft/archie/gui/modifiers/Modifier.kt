/*
 * Copyright 2019 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package net.kernelpanicsoft.archie.gui.modifiers

import net.minecraft.network.chat.Component

/**
 * Changes how a widget looks, is placed or reacts to input. Modifiers are chained, as in `Modifier.size(20).padding(2)`.
 *
 * Taken from Jetpack Compose UI, so that Archie doesn't need to depend on it.
 */
interface Modifier {

	/** Goes through the elements from first to last, passing the result of each [operation] on to the next. */
	fun <R> foldIn(initial: R, operation: (R, Element<*>) -> R): R

	/** Goes through the elements from last to first, passing the result of each [operation] on to the next. */
	fun <R> foldOut(initial: R, operation: (Element<*>, R) -> R): R

	/**
	 * Returns `true` if [predicate] returns true for any [Element] in this [Modifier].
	 */
	fun any(predicate: (Element<*>) -> Boolean): Boolean

	/**
	 * Returns `true` if [predicate] returns true for all [Element]s in this [Modifier] or if
	 * this [Modifier] contains no [Element]s.
	 */
	fun all(predicate: (Element<*>) -> Boolean): Boolean

	/** This modifier followed by [other]. */
	infix fun then(other: Modifier): Modifier =
		if (other === Modifier) this else CombinedModifier(this, other)

	/**
	 * A single element contained within a [Modifier] chain.
	 */
	interface Element<Self : Element<Self>> : Modifier {
		override fun <R> foldIn(initial: R, operation: (R, Element<*>) -> R): R =
			operation(initial, this)

		override fun <R> foldOut(initial: R, operation: (Element<*>, R) -> R): R =
			operation(this, initial)

		override fun any(predicate: (Element<*>) -> Boolean): Boolean = predicate(this)

		override fun all(predicate: (Element<*>) -> Boolean): Boolean = predicate(this)

		fun mergeWith(other: Self): Self

		@Suppress("UNCHECKED_CAST")
		private fun castSelf(other: Element<*>): Self = other as Self

		fun unsafeMergeWith(other: Element<*>) = mergeWith(castSelf(other))

		/**
		 * Converts this modifier element to a debug [Component] representation.
		 */
		fun toComponent(): Component = Component.literal(toString())
	}

	/** An empty modifier, to start a chain with. */
	// The companion object implements `Modifier` so that it may be used  as the start of a
	// modifier extension factory expression.
	companion object : Modifier {
		override fun <R> foldIn(initial: R, operation: (R, Element<*>) -> R): R = initial
		override fun <R> foldOut(initial: R, operation: (Element<*>, R) -> R): R = initial
		override fun any(predicate: (Element<*>) -> Boolean): Boolean = false
		override fun all(predicate: (Element<*>) -> Boolean): Boolean = true
		override infix fun then(other: Modifier): Modifier = other
		override fun toString() = "Modifier"
	}
}

/**
 * A node in a [Modifier] chain. A CombinedModifier always contains at least two elements;
 * a Modifier [outer] that wraps around the Modifier [inner].
 */
class CombinedModifier(
	private val outer: Modifier,
	private val inner: Modifier
) : Modifier {
	override fun <R> foldIn(initial: R, operation: (R, Modifier.Element<*>) -> R): R =
		inner.foldIn(outer.foldIn(initial, operation), operation)

	override fun <R> foldOut(initial: R, operation: (Modifier.Element<*>, R) -> R): R =
		outer.foldOut(inner.foldOut(initial, operation), operation)

	override fun any(predicate: (Modifier.Element<*>) -> Boolean): Boolean =
		outer.any(predicate) || inner.any(predicate)

	override fun all(predicate: (Modifier.Element<*>) -> Boolean): Boolean =
		outer.all(predicate) && inner.all(predicate)

	override fun equals(other: Any?): Boolean =
		other is CombinedModifier && outer == other.outer && inner == other.inner

	override fun hashCode(): Int = outer.hashCode() + 31 * inner.hashCode()

	override fun toString() = "[" + foldIn("") { acc, element ->
		if (acc.isEmpty()) element.toString() else "$acc, $element"
	} + "]"
}

/** Every element of type [T], in order. */
inline fun <reified T : Modifier.Element<T>> Modifier.getAll(): List<T> =
	foldIn(mutableListOf()) { acc, element ->
		if (element is T) acc.apply { add(element) } else acc
	}