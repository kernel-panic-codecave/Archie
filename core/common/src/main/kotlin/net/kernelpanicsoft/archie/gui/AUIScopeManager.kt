package net.kernelpanicsoft.archie.gui

import kotlinx.coroutines.CoroutineScope

/**
 * The coroutine scopes of every open Archie screen, for running something on all of them. Screens add theirs
 * when they start and remove it when they close.
 */
object AUIScopeManager {
    /** The set of all currently active GUI coroutine scopes. */
    val scopes = mutableSetOf<CoroutineScope>()
}