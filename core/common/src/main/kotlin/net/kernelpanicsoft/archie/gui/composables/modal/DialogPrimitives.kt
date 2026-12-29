package net.kernelpanicsoft.archie.gui.composables.modal

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import net.kernelpanicsoft.archie.gui.composables.basic.Text
import net.kernelpanicsoft.archie.gui.composables.containers.Surface
import net.kernelpanicsoft.archie.gui.composables.input.Button
import net.kernelpanicsoft.archie.gui.composables.input.textfield.BasicTextField
import net.kernelpanicsoft.archie.gui.layer.ModalScope
import net.kernelpanicsoft.archie.gui.layout.Alignment
import net.kernelpanicsoft.archie.gui.layout.Arrangement
import net.kernelpanicsoft.archie.gui.layout.Column
import net.kernelpanicsoft.archie.gui.layout.Row
import net.kernelpanicsoft.archie.gui.modifiers.Modifier
import net.kernelpanicsoft.archie.gui.modifiers.position.margin
import net.kernelpanicsoft.archie.gui.modifiers.position.padding
import net.kernelpanicsoft.archie.gui.modifiers.sizeIn
import net.kernelpanicsoft.archie.gui.modifiers.width
import net.kernelpanicsoft.archie.gui.theme.LocalTheme
import net.minecraft.network.chat.Component

/** Value-label pair used by [ChoiceDialog]. */
data class ModalChoice<T>(
    val value: T,
    val label: Component,
    val enabled: Boolean = true,
)

/** Shared [Surface] layout (title, body, bottom action row) used by all built-in dialog composables. */
@Composable
private fun ModalDialogScaffold(
    title: Component,
    modifier: Modifier = Modifier,
    body: @Composable () -> Unit,
    actions: @Composable () -> Unit,
) {
    // Padding on the Surface itself, not margin on the inner Column, matching ConfirmDialog -
    // margin only grows the parent, it doesn't shrink what content measures against.
    Surface(modifier = Modifier.padding(4).then(modifier)) {
        Column(verticalArrangement = Arrangement.spacedBy(4), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = title,
                color = LocalTheme.current.darkTextColor,
                dropShadow = false,
            )
            body()
            Row(
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.margin(top = 4),
            ) { actions() }
        }
    }
}

/**
 * A dialog with any content, and buttons to confirm and cancel. It closes after either.
 *
 * @param title the title
 * @param confirmText the text of the confirm button
 * @param cancelText the text of the cancel button
 * @param onConfirm called when the player confirms
 * @param onCancel called when the player cancels
 * @param content what's above the buttons
 */
@Composable
fun ModalScope.ConfirmDialog(
    title: Component = Component.literal("Confirm Dialog"),
    confirmText: Component = Component.literal("Confirm"),
    cancelText: Component = Component.literal("Cancel"),
    onConfirm: () -> Unit = {},
    onCancel: () -> Unit = {},
    content: @Composable () -> Unit,
) {
    ModalDialogScaffold(
        title = title,
        body = content,
        actions = {
            Button(
                onClick = {
                    onConfirm()
                    dismiss()
                },
            ) {
                Text(confirmText, dropShadow = false)
            }
            Button(
                onClick = {
                    onCancel()
                    dismiss()
                },
            ) {
                Text(cancelText, dropShadow = false)
            }
        },
    )
}

/**
 * A dialog with a message and a single button, which closes it.
 *
 * @param title the title
 * @param message the message
 * @param confirmText the text of the button
 * @param onConfirm called when it's pressed
 */
@Composable
fun ModalScope.AlertDialog(
    title: Component,
    message: Component,
    confirmText: Component = Component.literal("OK"),
    onConfirm: () -> Unit = {},
) {
    ModalDialogScaffold(
        title = title,
        modifier = Modifier.sizeIn(minWidth = 150, minHeight = 60),
        body = {
            Text(text = message, dropShadow = false, color = LocalTheme.current.darkTextColor)
        },
        actions = {
            Button(
                onClick = {
                    onConfirm()
                    dismiss()
                },
            ) {
                Text(confirmText, dropShadow = false)
            }
        },
    )
}

/**
 * A dialog that asks for a line of text. It closes after either button.
 *
 * @param title the title
 * @param initialValue the text it starts with
 * @param prompt the text above the field
 * @param confirmText the text of the confirm button
 * @param cancelText the text of the cancel button
 * @param validator whether the text can be confirmed
 * @param onConfirm called with the text when the player confirms
 * @param onCancel called when the player cancels
 */
@Composable
fun ModalScope.PromptDialog(
    title: Component,
    initialValue: String = "",
    prompt: Component = Component.literal("Enter a value:"),
    confirmText: Component = Component.literal("Confirm"),
    cancelText: Component = Component.literal("Cancel"),
    validator: (String) -> Boolean = { true },
    onConfirm: (String) -> Unit,
    onCancel: () -> Unit = {},
) {
    var value by remember(initialValue) { mutableStateOf(initialValue) }

    ModalDialogScaffold(
        title = title,
        modifier = Modifier.sizeIn(minWidth = 180, minHeight = 80),
        body = {
            Column(verticalArrangement = Arrangement.spacedBy(3)) {
                Text(text = prompt, dropShadow = false, color = LocalTheme.current.darkTextColor)
                BasicTextField(
                    value = value,
                    onValueChange = { value = it },
                    modifier = Modifier.width(150),
                )
            }
        },
        actions = {
            Button(
                onClick = {
                    onCancel()
                    dismiss()
                },
            ) {
                Text(cancelText, dropShadow = false)
            }
            Button(
                enabled = validator(value),
                onClick = {
                    onConfirm(value)
                    dismiss()
                },
            ) {
                Text(confirmText, dropShadow = false)
            }
        },
    )
}

/**
 * A dialog with a button for each option, and one to cancel. It closes after any of them.
 *
 * @param title the title
 * @param message text above the options, or `null` for none
 * @param choices the options, in order
 * @param cancelText the text of the cancel button
 * @param onSelected called with the value of the option picked
 * @param onCancel called when the player cancels
 */
@Composable
fun <T> ModalScope.ChoiceDialog(
    title: Component,
    message: Component? = null,
    choices: List<ModalChoice<T>>,
    cancelText: Component = Component.literal("Cancel"),
    onSelected: (T) -> Unit,
    onCancel: () -> Unit = {},
) {
    ModalDialogScaffold(
        title = title,
        modifier = Modifier.sizeIn(minWidth = 170, minHeight = 70),
        body = {
            Column(verticalArrangement = Arrangement.spacedBy(3)) {
                if (message != null) {
                    Text(text = message, dropShadow = false, color = LocalTheme.current.darkTextColor)
                }
                Column(verticalArrangement = Arrangement.spacedBy(2)) {
                    choices.forEach { choice ->
                        Button(
                            enabled = choice.enabled,
                            modifier = Modifier.width(150),
                            onClick = {
                                onSelected(choice.value)
                                dismiss()
                            },
                        ) {
                            Text(choice.label, dropShadow = false)
                        }
                    }
                }
            }
        },
        actions = {
            Button(
                onClick = {
                    onCancel()
                    dismiss()
                },
            ) {
                Text(cancelText, dropShadow = false)
            }
        },
    )
}


