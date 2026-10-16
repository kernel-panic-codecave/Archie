package net.kernelpanicsoft.archie.config.builder

import me.shedaniel.clothconfig2.gui.entries.TooltipListEntry
import net.kernelpanicsoft.archie.gui.util.KColor
import net.kernelpanicsoft.archie.gui.util.KGradient
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.components.Button
import net.minecraft.client.gui.components.EditBox
import net.minecraft.client.gui.components.events.GuiEventListener
import net.minecraft.client.gui.narration.NarratableEntry
import net.minecraft.network.chat.Component
import java.util.Optional
import java.util.function.Consumer
import java.util.function.Supplier
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Cloth Config entry editing a [KGradient]: a preview bar of the gradient with a handle under each stop. Click the bar
 * to add a stop there (its colour the gradient's at that point), drag a handle to move its stop, right-click one to
 * remove it (at least two are kept); the selected stop's colour is typed in hex in the box below
 * (`#RRGGBB`, or `#AARRGGBB` with [alpha]). A reset button restores the default.
 */
class GradientEntry(
	fieldName: Component,
	value: KGradient,
	resetButtonKey: Component,
	private val defaultValue: Supplier<KGradient>?,
	private val saveConsumer: Consumer<KGradient>?,
	tooltip: Supplier<Optional<Array<Component>>>,
	private val alpha: Boolean,
	requiresRestart: Boolean,
) : TooltipListEntry<KGradient>(fieldName, tooltip, requiresRestart) {
	private val original = value.sorted()
	private var gradient = original
	/** The selected stop's index, the one the hex box edits and a drag moves. */
	private var selected = 0
	private var dragging = false

	private val hexBox = EditBox(Minecraft.getInstance().font, 0, 0, 72, 16, Component.empty()).apply {
		setMaxLength(9)
		setResponder { text -> parse(text)?.let { color -> setStop(selected, gradient.stops[selected].copy(color = color), keepHex = true) } }
	}
	private val resetButton = Button.builder(resetButtonKey) {
		gradient = defaultValue?.get()?.sorted() ?: gradient
		selected = selected.coerceAtMost(gradient.stops.size - 1)
		refreshHex()
	}.bounds(0, 0, Minecraft.getInstance().font.width(resetButtonKey) + 6, 20).build()
	private val widgets = listOf(hexBox, resetButton)

	// The bar's area, as last drawn.
	private var barX = 0
	private var barY = 0
	private var barWidth = 0

	init {
		refreshHex()
	}

	override fun getValue(): KGradient = gradient

	override fun getDefaultValue(): Optional<KGradient> = Optional.ofNullable(defaultValue?.get())

	override fun isEdited(): Boolean = super.isEdited() || gradient != original

	override fun save() {
		saveConsumer?.accept(gradient)
	}

	override fun getItemHeight(): Int = 46

	override fun children(): List<GuiEventListener> = widgets

	override fun narratables(): List<NarratableEntry> = widgets

	override fun render(graphics: GuiGraphics, index: Int, y: Int, x: Int, entryWidth: Int, entryHeight: Int, mouseX: Int, mouseY: Int, isHovered: Boolean, delta: Float) {
		super.render(graphics, index, y, x, entryWidth, entryHeight, mouseX, mouseY, isHovered, delta)
		val font = Minecraft.getInstance().font
		val editable = isEditable
		resetButton.active = editable && defaultValue != null && defaultValue.get() != gradient
		resetButton.x = x + entryWidth - resetButton.width
		resetButton.y = y
		graphics.drawString(font, displayedFieldName, x, y + 6, preferredTextColor)
		// The bar, left of the reset button.
		barWidth = 150
		barX = resetButton.x - 4 - barWidth
		barY = y + 2
		for (i in 0 until barWidth) {
			val c = gradient.sample(i / (barWidth - 1f))
			// (Over a checkerboard where it's see-through.)
			val check = if (((i / 4) + 0) % 2 == 0) 0xFF999999.toInt() else 0xFF666666.toInt()
			graphics.fill(barX + i, barY, barX + i + 1, barY + 12, check)
			graphics.fill(barX + i, barY, barX + i + 1, barY + 12, argb(c))
		}
		graphics.renderOutline(barX - 1, barY - 1, barWidth + 2, 14, 0xFF000000.toInt())
		// A handle under each stop: a small tab, outlined white when selected.
		for ((k, stop) in gradient.stops.withIndex()) {
			val hx = handleX(stop.position)
			val outline = if (k == selected) 0xFFFFFFFF.toInt() else 0xFF000000.toInt()
			graphics.fill(hx - 3, barY + 14, hx + 4, barY + 21, outline)
			graphics.fill(hx - 2, barY + 15, hx + 3, barY + 20, argb(stop.color, opaque = true))
		}
		// The selected stop's colour, in hex.
		hexBox.x = barX
		hexBox.y = y + 26
		hexBox.setEditable(editable)
		hexBox.render(graphics, mouseX, mouseY, delta)
		graphics.drawString(font, "%d%%".format((gradient.stops[selected].position * 100).roundToInt()), barX + 78, y + 30, 0xFFAAAAAA.toInt())
		resetButton.render(graphics, mouseX, mouseY, delta)
	}

	override fun mouseClicked(mouseX: Double, mouseY: Double, button: Int): Boolean {
		if (isEditable && mouseX >= barX - 3 && mouseX <= barX + barWidth + 3) {
			val onHandles = mouseY >= barY + 13 && mouseY <= barY + 22
			val onBar = mouseY >= barY && mouseY < barY + 13
			if (onHandles || onBar) {
				val hit = gradient.stops.indices.minByOrNull { abs(handleX(gradient.stops[it].position) - mouseX) }
				val nearHandle = hit != null && abs(handleX(gradient.stops[hit].position) - mouseX) <= 4
				if (nearHandle && hit != null) {
					if (button == 1) {
						if (gradient.stops.size > 2) {
							gradient = KGradient(gradient.stops.filterIndexed { i, _ -> i != hit })
							selected = (if (selected >= hit) selected - 1 else selected).coerceIn(0, gradient.stops.size - 1)
							refreshHex()
						}
						return true
					}
					selected = hit
					dragging = true
					refreshHex()
					return true
				}
				if (onBar && button == 0) {
					val t = positionAt(mouseX)
					val stop = KGradient.Stop(t, gradient.sample(t))
					gradient = KGradient(gradient.stops + stop).sorted()
					selected = gradient.stops.indexOf(stop)
					dragging = true
					refreshHex()
					return true
				}
			}
		}
		return super.mouseClicked(mouseX, mouseY, button)
	}

	override fun mouseDragged(mouseX: Double, mouseY: Double, button: Int, dragX: Double, dragY: Double): Boolean {
		if (dragging) {
			setStop(selected, gradient.stops[selected].copy(position = positionAt(mouseX)), keepHex = true)
			return true
		}
		return super.mouseDragged(mouseX, mouseY, button, dragX, dragY)
	}

	override fun mouseReleased(mouseX: Double, mouseY: Double, button: Int): Boolean {
		if (dragging) {
			dragging = false
			return true
		}
		return super.mouseReleased(mouseX, mouseY, button)
	}

	/** Replaces stop [index] with [stop], keeping the stops sorted and the same stop selected. */
	private fun setStop(index: Int, stop: KGradient.Stop, keepHex: Boolean) {
		val stops = gradient.stops.toMutableList().also { it[index] = stop }
		val sorted = stops.withIndex().sortedBy { it.value.position }
		selected = sorted.indexOfFirst { it.index == index }
		gradient = KGradient(sorted.map { it.value })
		if (!keepHex) refreshHex()
	}

	private fun refreshHex() {
		val c = gradient.stops[selected].color
		hexBox.value = if (alpha) "#%02X%02X%02X%02X".format(c.alpha, c.red, c.green, c.blue) else "#%02X%02X%02X".format(c.red, c.green, c.blue)
	}

	private fun parse(text: String): KColor? {
		val hex = text.trim().removePrefix("#")
		val value = hex.toLongOrNull(16) ?: return null
		return when {
			hex.length == 6 -> KColor.ofRgb(value.toInt())
			hex.length == 8 && alpha -> KColor.ofArgb(value)
			else -> null
		}
	}

	private fun handleX(position: Float): Int = barX + (position * (barWidth - 1)).roundToInt()

	private fun positionAt(mouseX: Double): Float = ((mouseX - barX) / (barWidth - 1)).toFloat().coerceIn(0f, 1f)

	private fun argb(c: KColor, opaque: Boolean = false): Int =
		((if (opaque || !alpha) 255 else c.alpha) shl 24) or (c.red shl 16) or (c.green shl 8) or c.blue
}
