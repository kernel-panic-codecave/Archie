package net.kernelpanicsoft.archie.gui.focus

import net.kernelpanicsoft.archie.gui.layout.LayoutNode
import net.kernelpanicsoft.archie.gui.modifiers.input.CharEvent
import net.kernelpanicsoft.archie.gui.modifiers.input.FocusableModifier
import net.kernelpanicsoft.archie.gui.modifiers.input.KeyEvent
import net.kernelpanicsoft.archie.gui.modifiers.input.OnCharTypedModifier
import net.kernelpanicsoft.archie.gui.modifiers.input.OnKeyEventModifier
import net.minecraft.client.gui.ComponentPath
import net.minecraft.client.gui.components.events.GuiEventListener
import net.minecraft.client.gui.navigation.FocusNavigationEvent
import net.minecraft.client.gui.navigation.ScreenRectangle

/**
 * Makes a node with a [FocusableModifier] available to Minecraft's keyboard navigation, and to controller mods.
 *
 * New ones are made each time `children()` is called. Minecraft finds the focused one with `indexOf`, so two for the
 * same node have to be equal, or Tab would always start from the beginning.
 */
class LayoutNodeFocusAdapter(val node: LayoutNode) : GuiEventListener {

    private val focusable: FocusableModifier?
        get() = node.get<FocusableModifier>()

    override fun equals(other: Any?): Boolean = other is LayoutNodeFocusAdapter && other.node === node
    override fun hashCode(): Int = System.identityHashCode(node)

    override fun getRectangle(): ScreenRectangle {
        val (x, y) = node.absoluteCoords
        return ScreenRectangle(x, y, node.width, node.height)
    }

    override fun isFocused(): Boolean = focusable?.focused?.value == true

    override fun setFocused(focused: Boolean) {
        val f = focusable ?: return
        f.setFocused(focused)
        // Can be called twice, which does no harm.
        if (focused) f.bringIntoViewParent?.bringIntoView(node)
    }

    // The default is null, and Tab would then skip this.
    override fun nextFocusPath(event: FocusNavigationEvent): ComponentPath? =
        if (!isFocused()) ComponentPath.leaf(this) else null

    /** Passes the key to the node's [OnKeyEventModifier]s. */
    override fun keyPressed(keyCode: Int, scanCode: Int, modifiers: Int): Boolean {
        val event = KeyEvent(keyCode, scanCode, modifiers)
        node.modifier.foldIn(Unit) { _, el ->
            if (el is OnKeyEventModifier && !event.isConsumed) el.onEvent(node, event)
        }
        return event.isConsumed
    }

    /** Passes the character to the node's [OnCharTypedModifier]s. */
    override fun charTyped(codePoint: Char, modifiers: Int): Boolean {
        val event = CharEvent(codePoint, modifiers)
        node.modifier.foldIn(Unit) { _, el ->
            if (el is OnCharTypedModifier && !event.isConsumed) el.onEvent(node, event)
        }
        return event.isConsumed
    }
}

/**
 * Every node below [root] with a [FocusableModifier], in the order Tab goes through them. The screens return these from
 * `children()`.
 */
internal fun collectFocusableChildren(root: LayoutNode): List<GuiEventListener> = buildList {
    fun visit(node: LayoutNode) {
        if (node.get<FocusableModifier>() != null) add(LayoutNodeFocusAdapter(node))
        node.children.toList().forEach(::visit)
    }
    visit(root)
}
