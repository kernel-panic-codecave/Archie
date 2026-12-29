package net.kernelpanicsoft.archie.gametest.internal.tests

import androidx.compose.runtime.SideEffect
import net.kernelpanicsoft.archie.gametest.ClientGameTest
import net.kernelpanicsoft.archie.gametest.ClientGameTestContext
import net.kernelpanicsoft.archie.gametest.LayerSelector
import net.kernelpanicsoft.archie.gametest.waitForScreen
import net.kernelpanicsoft.archie.gui.ComposeScreen
import net.kernelpanicsoft.archie.gui.composables.basic.Text
import net.kernelpanicsoft.archie.gui.composables.input.Button
import net.kernelpanicsoft.archie.gui.composables.modal.ModalChoice
import net.kernelpanicsoft.archie.gui.composables.theme.TextureStates
import net.kernelpanicsoft.archie.gui.layer.LocalLayerManager
import net.kernelpanicsoft.archie.gui.layout.Column
import net.kernelpanicsoft.archie.gui.nodes.UINode
import net.kernelpanicsoft.archie.gui.theme.LocalTheme
import net.kernelpanicsoft.archie.gui.theme.Theme
import net.minecraft.network.chat.Component
import org.lwjgl.glfw.GLFW
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

/**
 * Tests the dialogs, such as [net.kernelpanicsoft.archie.gui.composables.modal.PromptDialog]: their nodes, typing, buttons
 * that are disabled, and closing them. They're opened from [ModalComponentsProbeScreen], which doesn't need a world.
 */
@Suppress("unused")
class ModalComponentsGameTest {
    @ClientGameTest
    fun ClientGameTestContext.testAlertDialogConfirmDismisses() {
        val confirmed = AtomicBoolean(false)
        setScreen { ModalComponentsProbeScreen(onAlertConfirm = { confirmed.set(true) }) }
        waitForScreen<ModalComponentsProbeScreen> {
            assertEquals(1, layerCount)
            val triggers = baseLayer.rootNode { nodes("Button") }
            triggers[0] { click() } // "Open Alert"
            waitFor { _ -> layerCount == 2 }

            node("Surface", layer = LayerSelector.Top) {
                val buttons = nodes("Button")
                assertTrue(buttons.size == 1) { "Expected AlertDialog to have exactly 1 action button, found ${buttons.size}" }
                buttons[0] { click() }
            }

            waitFor { _ -> layerCount == 1 }
            assertTrue(confirmed.get()) { "Expected AlertDialog's onConfirm to fire" }
        }
    }

    @ClientGameTest
    fun ClientGameTestContext.testPromptDialogValidatorDisablesConfirmUntilTyped() {
        val confirmedValue = AtomicReference<String?>(null)
        setScreen { ModalComponentsProbeScreen(onPromptConfirm = { confirmedValue.set(it) }) }
        waitForScreen<ModalComponentsProbeScreen> {
            val triggers = baseLayer.rootNode { nodes("Button") }
            triggers[1] { click() } // "Open Prompt"
            waitFor { _ -> layerCount == 2 }

            node("Surface", layer = LayerSelector.Top) {
                assertHasDescendant("TextFieldCore")
                val buttons = nodes("Button")
                assertTrue(buttons.size == 2) { "Expected PromptDialog to have 2 action buttons (cancel, confirm), found ${buttons.size}" }
                val confirmButton = buttons[1]

                // The text is empty at first, which the validator doesn't accept.
                confirmButton {
                    assertRenderState(TextureStates.DISABLED) { "Expected the confirm button to render DISABLED while the field is blank" }
                }

                node("TextFieldCore") { click(); type("hello") }
                waitForComposeIdle()

                confirmButton {
                    assertTrue(renderState != TextureStates.DISABLED) { "Expected the confirm button to no longer be disabled once the field has text" }
                }

                confirmButton { click() }
            }

            waitFor { _ -> layerCount == 1 }
            assertEquals("hello", confirmedValue.get()) { "Expected PromptDialog's onConfirm to report the typed value" }
        }
    }

    @ClientGameTest
    fun ClientGameTestContext.testChoiceDialogSelectsEnabledOptionAndSkipsDisabled() {
        val selected = AtomicReference<String?>(null)
        setScreen { ModalComponentsProbeScreen(onChoiceSelected = { selected.set(it) }) }
        waitForScreen<ModalComponentsProbeScreen> {
            val triggers = baseLayer.rootNode { nodes("Button") }
            triggers[2] { click() } // "Open Choice"
            waitFor { _ -> layerCount == 2 }
            waitForComposeIdle()

            node("Surface", layer = LayerSelector.Top) {
                val buttons = nodes("Button")
                // 3 choices ("alpha", "beta", disabled "locked") + 1 cancel button, in that order.
                assertTrue(buttons.size == 4) { "Expected ChoiceDialog to have 4 buttons (3 choices + cancel), found ${buttons.size}" }

                buttons[2] {
                    assertRenderState(TextureStates.DISABLED) { "Expected the disabled 'locked' choice to render DISABLED" }
                }

                buttons[1] { click() } // "beta"
            }

            waitFor { _ -> layerCount == 1 }
            assertEquals("beta", selected.get()) { "Expected ChoiceDialog's onSelected to report the clicked choice" }
        }
    }

    @ClientGameTest
    fun ClientGameTestContext.testConfirmDialogConfirmAndCancelFlows() {
        val confirmed = AtomicBoolean(false)
        val cancelled = AtomicBoolean(false)
        setScreen {
            ModalComponentsProbeScreen(
                onConfirmDialogConfirm = { confirmed.set(true) },
                onConfirmDialogCancel = { cancelled.set(true) },
            )
        }
        waitForScreen<ModalComponentsProbeScreen> {
            val triggers = baseLayer.rootNode { nodes("Button") }

            // Confirm path.
            triggers[3] { click() } // "Open Confirm"
            waitFor { _ -> layerCount == 2 }
            node("Surface", layer = LayerSelector.Top) {
                val buttons = nodes("Button")
                assertTrue(buttons.size == 2) { "Expected ConfirmDialog to have 2 action buttons (confirm, cancel), found ${buttons.size}" }
                buttons[0] { click() } // confirm is first, see ConfirmDialog.kt
            }
            // This dialog closes after an animation, so waitForComposeIdle isn't enough.
            waitFor { _ -> layerCount == 1 }
            assertTrue(confirmed.get()) { "Expected ConfirmDialog's onConfirm to fire" }

            // Cancel path.
            triggers[3] { click() } // "Open Confirm" again
            waitFor { _ -> layerCount == 2 }
            node("Surface", layer = LayerSelector.Top) {
                val buttons = nodes("Button")
                buttons[1] { click() } // cancel is second
            }
            waitFor { _ -> layerCount == 1 }
            assertTrue(cancelled.get()) { "Expected ConfirmDialog's onCancel to fire" }
        }
    }

    @ClientGameTest
    fun ClientGameTestContext.testModalOpenResetsBaseScreenFocus() {
        setScreen { ModalComponentsProbeScreen() }
        waitForScreen<ModalComponentsProbeScreen> {
            getInput().pressKey(GLFW.GLFW_KEY_TAB)
            waitForComposeIdle()

            val triggers = baseLayer.rootNode { nodes("Button") }
            triggers[0] {
                assertRenderState(TextureStates.FOCUSED) { "Expected Tab to vanilla-focus the first base-screen button" }
            }

            // Opened with the mouse, so the keyboard focus is still on the first button. The dialog has to clear it.
            triggers[3] { click() } // "Open Confirm"
            waitFor { _ -> layerCount == 2 }
            waitForComposeIdle()

            triggers[0] {
                assertTrue(renderState != TextureStates.FOCUSED) {
                    "Expected the base screen's button to lose vanilla focus once a modal opened on top of it"
                }
            }
        }
    }

    @ClientGameTest
    fun ClientGameTestContext.testModalInheritsRootTheme() {
        // A modal is a separate composition, so it only gets the screen's theme if it's passed on.
        val capturedType = AtomicReference<String?>(null)
        setScreen { ModalThemeProbeScreen(onModalThemeCaptured = { capturedType.set(it) }) }
        waitForScreen<ModalThemeProbeScreen> {
            assertEquals(1, layerCount)
            baseLayer.rootNode { nodes("Button") }[0] { click() } // "Open Modal"
            waitFor { _ -> layerCount == 2 }
            waitForComposeIdle()
            assertEquals("bedrock", capturedType.get()) {
                "Expected the modal to inherit the root Theme's type instead of LocalTheme's own default"
            }
        }
    }

    @ClientGameTest
    fun ClientGameTestContext.testModalInheritsNestedThemeOverride() {
        // A modal opened from within a nested Theme gets that one, and not the screen's.
        val capturedType = AtomicReference<String?>(null)
        setScreen { ModalThemeProbeScreen(nestedOverrideType = "java", onModalThemeCaptured = { capturedType.set(it) }) }
        waitForScreen<ModalThemeProbeScreen> {
            baseLayer.rootNode { nodes("Button") }[0] { click() } // "Open Modal", inside the nested override
            waitFor { _ -> layerCount == 2 }
            waitForComposeIdle()
            assertEquals("java", capturedType.get()) {
                "Expected the modal to inherit the nested Theme override, not the outer root theme"
            }
        }
    }
}

private class ModalThemeProbeScreen(
    private val nestedOverrideType: String? = null,
    private val onModalThemeCaptured: (String) -> Unit = {},
) : ComposeScreen(Component.literal("Modal Theme Probe")) {
    override fun init() {
        super.init()
        start {
            Theme(type = "bedrock") {
                val layers = LocalLayerManager.current
                val openModal: (UINode) -> Unit = {
                    layers.modal {
                        val theme = LocalTheme.current
                        SideEffect { onModalThemeCaptured(theme.type) }
                        Text(Component.literal("Modal"), dropShadow = false)
                    }
                }
                Column {
                    if (nestedOverrideType != null) {
                        Theme(type = nestedOverrideType) {
                            Button(onClick = openModal) { Text(Component.literal("Open Modal"), dropShadow = false) }
                        }
                    } else {
                        Button(onClick = openModal) { Text(Component.literal("Open Modal"), dropShadow = false) }
                    }
                }
            }
        }
    }
}

private class ModalComponentsProbeScreen(
    private val onAlertConfirm: () -> Unit = {},
    private val onPromptConfirm: (String) -> Unit = {},
    private val onChoiceSelected: (String) -> Unit = {},
    private val onConfirmDialogConfirm: () -> Unit = {},
    private val onConfirmDialogCancel: () -> Unit = {},
) : ComposeScreen(Component.literal("Modal Components Probe")) {
    override fun init() {
        super.init()
        start {
            val layers = LocalLayerManager.current
            Column {
                Button(onClick = {
                    layers.alertDialog(
                        title = Component.literal("Alert"),
                        message = Component.literal("Something happened."),
                        onConfirm = onAlertConfirm,
                    )
                }) { Text(Component.literal("Open Alert"), dropShadow = false) }

                Button(onClick = {
                    layers.promptDialog(
                        title = Component.literal("Prompt"),
                        initialValue = "",
                        validator = { it.isNotBlank() },
                        onConfirm = onPromptConfirm,
                    )
                }) { Text(Component.literal("Open Prompt"), dropShadow = false) }

                Button(onClick = {
                    layers.choiceDialog(
                        title = Component.literal("Choice"),
                        choices = listOf(
                            ModalChoice("alpha", Component.literal("Alpha")),
                            ModalChoice("beta", Component.literal("Beta")),
                            ModalChoice("locked", Component.literal("Locked"), enabled = false),
                        ),
                        onSelected = onChoiceSelected,
                    )
                }) { Text(Component.literal("Open Choice"), dropShadow = false) }

                Button(onClick = {
                    layers.confirmDialog(
                        title = Component.literal("Confirm"),
                        onConfirm = onConfirmDialogConfirm,
                        onCancel = onConfirmDialogCancel,
                    ) {
                        Text(Component.literal("Are you sure?"), dropShadow = false)
                    }
                }) { Text(Component.literal("Open Confirm"), dropShadow = false) }
            }
        }
    }
}
