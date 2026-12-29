package net.kernelpanicsoft.archie.gui.interaction

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow

/**
 * The interactions with a widget: pressing, hovering, focusing and dragging. Pass one to a widget to find out about its
 * state elsewhere.
 */
interface InteractionSource {
    val interactions: Flow<Interaction>
}

/** An [InteractionSource] that can also emit new [Interaction]s into itself. */
interface MutableInteractionSource : InteractionSource {
    /** Reports an interaction. It always succeeds. */
    fun tryEmit(interaction: Interaction): Boolean
}

/** Creates a new, independent [MutableInteractionSource]. */
fun MutableInteractionSource(): MutableInteractionSource = MutableInteractionSourceImpl()

private class MutableInteractionSourceImpl : MutableInteractionSource {
    // Drop the oldest when full. By default the newest would be lost, and a widget could seem focused when it isn't.
    private val flow = MutableSharedFlow<Interaction>(extraBufferCapacity = 16, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    override val interactions: Flow<Interaction> = flow
    override fun tryEmit(interaction: Interaction): Boolean = flow.tryEmit(interaction)
}

/** Subscribes to [InteractionSource.interactions], reducing matching interactions to a [State]. */
@Composable
private fun <T> InteractionSource.collectAsState(initial: T, reduce: (T, Interaction) -> T): State<T> {
    val state = remember(this) { mutableStateOf(initial) }
    LaunchedEffect(this) {
        interactions.collect { interaction -> state.value = reduce(state.value, interaction) }
    }
    return state
}

/** `true` while a [PressInteraction.Press] is active (until its [PressInteraction.Release]/[PressInteraction.Cancel]). */
@Composable
fun InteractionSource.collectIsPressedAsState(): State<Boolean> = collectAsState(false) { current, interaction ->
    when (interaction) {
        is PressInteraction.Press -> true
        is PressInteraction.Release, is PressInteraction.Cancel -> false
        else -> current
    }
}

/** `true` while the pointer is hovering the component. */
@Composable
fun InteractionSource.collectIsHoveredAsState(): State<Boolean> = collectAsState(false) { current, interaction ->
    when (interaction) {
        is HoverInteraction.Enter -> true
        is HoverInteraction.Exit -> false
        else -> current
    }
}

/** `true` while the component holds vanilla keyboard/controller focus. */
@Composable
fun InteractionSource.collectIsFocusedAsState(): State<Boolean> = collectAsState(false) { current, interaction ->
    when (interaction) {
        is FocusInteraction.Focus -> true
        is FocusInteraction.Unfocus -> false
        else -> current
    }
}

/** `true` while a drag is active (until its [DragInteraction.Stop]/[DragInteraction.Cancel]). */
@Composable
fun InteractionSource.collectIsDraggedAsState(): State<Boolean> = collectAsState(false) { current, interaction ->
    when (interaction) {
        is DragInteraction.Start -> true
        is DragInteraction.Stop, is DragInteraction.Cancel -> false
        else -> current
    }
}
