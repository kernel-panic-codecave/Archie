package net.kernelpanicsoft.archie.gui.layout

/**
 * A density-independent pixel unit used throughout the layout system. Currently an alias for
 * [Int] since GUI measurements map 1:1 to Minecraft GUI pixels (no separate density scaling).
 */
typealias Dp = Int

/** This number as a [Dp], so that `16.dp` works as in Jetpack Compose. One dp is one pixel. */
inline val Int.dp: Int get() = this