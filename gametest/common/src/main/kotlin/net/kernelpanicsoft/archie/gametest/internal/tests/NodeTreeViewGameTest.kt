package net.kernelpanicsoft.archie.gametest.internal.tests

import net.kernelpanicsoft.archie.gametest.ClientGameTest
import net.kernelpanicsoft.archie.gametest.ClientGameTestContext
import net.kernelpanicsoft.archie.gametest.waitForScreen
import net.kernelpanicsoft.archie.gui.ComposeScreen
import net.kernelpanicsoft.archie.gui.composables.basic.Text
import net.kernelpanicsoft.archie.gui.composables.containers.NodeGraphEditing
import net.kernelpanicsoft.archie.gui.composables.containers.NodeOffset
import net.kernelpanicsoft.archie.gui.composables.containers.NodeTreeView
import net.kernelpanicsoft.archie.gui.composables.containers.PannableCanvasState
import net.kernelpanicsoft.archie.gui.modifiers.Modifier
import net.kernelpanicsoft.archie.gui.modifiers.input.onKeyEvent
import net.kernelpanicsoft.archie.gui.modifiers.size
import net.kernelpanicsoft.archie.gui.theme.Theme
import net.minecraft.network.chat.Component
import org.lwjgl.glfw.GLFW

/** Client GameTest coverage for [NodeTreeView]'s editing gestures, driven through the screen's own input handlers. */
@Suppress("unused")
class NodeTreeViewGameTest {
	/**
	 * With box selection on, a middle-button drag on empty canvas pans it, and a left drag selects
	 * rather than pans - between the graph's nodes, beyond them, and with the canvas filling the
	 * screen; and a key reaches the caller's own handlers either way.
	 */
	@ClientGameTest
	fun ClientGameTestContext.testGesturesBetweenNodes() = checkGestures(offsetX = 80, offsetY = 50, fullscreen = false)

	@ClientGameTest
	fun ClientGameTestContext.testGesturesBeyondNodes() = checkGestures(offsetX = 100, offsetY = 108, fullscreen = false)

	@ClientGameTest
	fun ClientGameTestContext.testGesturesFullscreen() = checkGestures(offsetX = 100, offsetY = 150, fullscreen = true)

	private fun ClientGameTestContext.checkGestures(offsetX: Int, offsetY: Int, fullscreen: Boolean) {
		val state = PannableCanvasState()
		var boxes = 0
		var keys = 0
		setScreen { EditableTreeProbeScreen(state, onBox = { boxes++ }, onKey = { keys++ }) }
		waitForScreen<EditableTreeProbeScreen> {
			if (fullscreen) context.runOnClient { state.fullscreen = true }
			waitForLayer(if (fullscreen) 1 else 0) {
				node("PannableCanvas") {
					context.waitForComposeIdle()
					val (x, y) = context.computeOnClient {
						val (nx, ny) = node.absoluteCoords
						(nx + offsetX.toDouble()) to (ny + offsetY.toDouble())
					}
					fun drag(button: Int) = context.runOnClient { client ->
						val screen = client.screen ?: return@runOnClient
						screen.mouseClicked(x, y, button)
						screen.mouseDragged(x + 10, y, button, 10.0, 0.0)
						screen.mouseDragged(x + 20, y, button, 10.0, 0.0)
						screen.mouseReleased(x + 20, y, button)
					}

					drag(GLFW.GLFW_MOUSE_BUTTON_MIDDLE)
					context.waitForComposeIdle()
					val panned = context.computeOnClient { state.panX }
					assertTrue(panned == 20) { "Expected a middle drag at $x,$y to pan 20 pixels, got $panned" }

					drag(GLFW.GLFW_MOUSE_BUTTON_LEFT)
					context.waitForComposeIdle()
					assertTrue(context.computeOnClient { state.panX } == panned) { "Expected a left drag not to pan" }
					assertTrue(boxes == 1) { "Expected a left drag to box select once, got $boxes" }

					context.runOnClient { client -> client.screen?.keyPressed(GLFW.GLFW_KEY_V, 0, GLFW.GLFW_MOD_CONTROL) }
					assertTrue(keys == 1) { "Expected a key to reach the canvas's own handlers, got $keys" }
				}
			}
		}
	}
}

private class EditableTreeProbeScreen(
	private val state: PannableCanvasState,
	private val onBox: () -> Unit,
	private val onKey: () -> Unit,
) : ComposeScreen(Component.literal("Editable Tree Probe")) {
	override fun init() {
		super.init()
		start {
			Theme {
				NodeTreeView(
					roots = listOf("a", "b"),
					children = { emptyList() },
					modifier = Modifier.size(200, 120),
					state = state,
					editing = NodeGraphEditing(
						positionOf = { if (it == "a") NodeOffset(4, 4) else NodeOffset(150, 90) },
						onBoxSelect = { _: Map<String, NodeOffset> -> onBox() },
					),
					gestures = Modifier.onKeyEvent { _, _ -> onKey() },
				) { label ->
					Text(Component.literal(label), dropShadow = false)
				}
			}
		}
	}
}
