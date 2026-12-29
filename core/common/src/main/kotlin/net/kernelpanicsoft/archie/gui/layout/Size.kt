package net.kernelpanicsoft.archie.gui.layout

import androidx.compose.runtime.Immutable
import kotlinx.serialization.Serializable

/**
 * A width and height. An ordinary class, unlike [IntSize], for places where a value class would be boxed anyway.
 */
@Immutable
@Serializable
data class Size(
	val width: Int = 0,
	val height: Int = 0
)