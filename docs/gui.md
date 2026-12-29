# Screens and layout

Archie's screens are written with the [Compose runtime](https://developer.android.com/develop/ui/compose/mental-model). You write functions that describe what's on screen, and when a value they use changes, the screen updates. If you've used Jetpack Compose, `remember`, `mutableStateOf` and `LaunchedEffect` are the same ones. The widgets and modifiers are Archie's own and measure in GUI pixels.

This page covers screens, layout, input and dialogs. The widgets have [their own page](widgets.md).

## A plain screen

Extend `ComposeScreen` and call `start` from `init`:

```kotlin
class CounterScreen : ComposeScreen(Component.literal("Counter")) {
	override fun init() {
		super.init()
		start {
			Theme {
				Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
					var count by remember { mutableStateOf(0) }
					Column(verticalArrangement = Arrangement.spacedBy(4)) {
						Text(Component.literal("Count: $count"))
						TextButton(Component.literal("Add one")) { count++ }
					}
				}
			}
		}
	}
}
```

Open it like any other screen:

```kotlin
minecraft.setScreen(CounterScreen())
```

`Theme` decides what the widgets look like. See [Themes](themes.md).

## Container screens

A screen with item slots needs a menu, which runs on both the server and the client. The [getting started page](getting-started.md#the-menu-and-screen) has a complete example. These are the parts.

### Block entity menus

```kotlin
class CrateMenu(id: Int, inventory: Inventory, crate: CrateBlockEntity) :
	ComposeBlockContainerMenu<CrateBlockEntity, CrateMenu>(MyMenus.CRATE, id, inventory, crate) {

	override fun registerSlotHandlers() {
		handler("items", tile.items)
	}
}
```

`tile` is the block entity. Only the menu can use it, so add a property to the menu if the screen needs something from it. `handler` names a storage so the screen can place its slots, see [Storage](transfer.md#wiring-storage-into-a-menu).

The menu closes when the block is broken or the player is too far away. Override `stillValid` to change that, for example for a menu that a remote control opens.

### The screen

```kotlin
class CrateScreen(menu: CrateMenu, inventory: Inventory, title: Component) :
	ComposeContainerScreen<CrateMenu>(menu, inventory, title) {

	init {
		start {
			Theme {
				ContainerPanel {
					Slots("items", width = 9, height = 1)
				}
			}
		}
	}
}
```

!!! warning
	In a container screen, call `start` from the class's `init { }` block. In a plain `ComposeScreen`, call it from the `init()` function.

`Slots` lays out a grid of slots for one of the menu's storages. If you want a different arrangement, give it your own content with one `Slot()` for each slot:

```kotlin
Slots("items") {
	Row(horizontalArrangement = Arrangement.spacedBy(4)) {
		Slot()
		Slot()
		Slot()
	}
}
```

`ContainerPanel` is the standard background with the player's inventory at the bottom. To build that yourself, put `PlayerSlots()` where you want the inventory.

### Item menus

For a backpack or anything else held in the hand, use `ComposeItemContainerMenu`:

```kotlin
class BagMenu(id: Int, inventory: Inventory, access: ItemContainerAccess) :
	ComposeItemContainerMenu<BagMenu>(MyMenus.BAG, id, inventory, access) {

	val items by holder.itemField(27)

	@Sync
	var locked by holder.booleanField()

	override fun registerSlotHandlers() {
		handler("items", items)
	}
}
```

`holder` stores [fields](serialization.md#items) on the item. `access` tells the menu where the item is. For one in the player's inventory, use `PlayerInventoryItemAccess(player, slot, item)`.

While the menu is open, the bag's own slot is locked so it can't be put inside itself. If the item goes away, the menu closes.

### Showing synced values

`observeProperty` watches a [`@Sync`](serialization.md#sync) field of the block entity. Give your property the same name as the field, and a value to use until the first update arrives:

```kotlin
val burnTime by observeProperty { 0 }
Text(Component.literal("$burnTime"))
```

You can also set it. The new value is sent to the server and stored in the block entity:

```kotlin
var label by observeProperty { "" }
BasicTextField(value = label, onValueChange = { label = it })
```

Storages work too, if their field is marked `@Sync`, but screens can only show them. The server ignores changes to them. Leave out the default, and the value is `null` until it arrives:

```kotlin
val energy by observeProperty<ArchieEnergyStorage>()
energy?.let { EnergyBar(it) }
```

To use a different name from the field's, pass the field's name:

```kotlin
val ticks by observeProperty("burnTime", 0)
```

In an item menu, use `observeItemProperty` instead.

!!! warning
	Clients can write any synced field this way, except for storages. See the [note about `@Sync`](serialization.md#sync).

## Layout

`Row` and `Column` place things next to or below each other. `Box` puts them on top of each other.

```kotlin
Column(
	verticalArrangement = Arrangement.spacedBy(4),
	horizontalAlignment = Alignment.CenterHorizontally,
) {
	Text(Component.literal("Title"))
	Row(horizontalArrangement = Arrangement.spacedBy(8)) {
		TextButton(Component.literal("Yes")) { }
		TextButton(Component.literal("No")) { }
	}
}
```

Arrangement controls spacing along the direction of the row or column, and alignment controls the other direction. `Box` has one `contentAlignment` for both.

## Modifiers

Every widget takes a `Modifier` that changes its size, looks or behaviour. Chain them together:

```kotlin
Box(
	modifier = Modifier
		.size(80, 20)
		.background(KColor.DARK_GRAY)
		.border(KColor.WHITE, thickness = 1),
) {
	Text(Component.literal("Hello"))
}
```

**Size and position**

| Modifier | What it does |
|---|---|
| `size`, `width`, `height` | A fixed size |
| `sizeIn` | A smallest and largest size |
| `fillMaxSize`, `fillMaxWidth`, `fillMaxHeight` | Takes the available space, or part of it: `fillMaxWidth(0.5)` |
| `padding` | Space inside |
| `margin` | Space outside |
| `offset` | Moves it without affecting anything around it |
| `zIndex` | Draws it above or below its neighbours |

`padding` and `margin` take named arguments: `padding(all = 4)`, `padding(horizontal = 8, vertical = 4)`, or each side.

**Looks**

| Modifier | What it does |
|---|---|
| `background` | A colour, or a gradient between two |
| `border` | An outline |
| `texture` | A background texture |
| `tooltip` | Text shown on hover |
| `clipToBounds` | Cuts off anything that sticks out |

## Input

Widgets like `Button` handle input for you. To make something else clickable:

```kotlin
Box(
	modifier = Modifier.combinedClickable<UINode>(
		onClick = { _, _ -> select() },
		onDoubleClick = { _, _ -> open() },
		onLongClick = { _, _ -> showOptions() },
	),
) {
	Text(Component.literal("Click me"))
}
```

For full control, handle the events yourself:

```kotlin
Modifier
	.onPointerEvent<UINode>(PointerEventType.PRESS) { _, event ->
		println("Pressed at ${event.mouseX}, ${event.mouseY}")
		event.consume()
	}
	.onScroll<UINode> { _, event -> offset += event.scrollY }
	.onDrag<UINode> { _, event -> x += event.dragX }
	.onKeyEvent { _, event -> println("Key ${event.keyCode}") }
	.onCharTyped { _, event -> println("Typed ${event.codePoint}") }
```

Pointer events are `PRESS`, `RELEASE`, `MOVE`, `ENTER`, `EXIT`, `SCROLL` and `DRAG`. The versions that start with `GLOBAL_` fire wherever the mouse is, not only over the widget. `event.consume()` stops anything else from handling the event.

There are also `focusable`, `hoverable`, `pressable`, `draggable`, `toggleable` and `selectable`, which work with an `InteractionSource` in the same way as Jetpack Compose.

### Keyboard

Buttons, checkboxes, sliders and other controls can be used without a mouse. Tab and the arrow keys move between them, and Enter or Space activates one. The arrow keys also move sliders and scroll lists.

## Dialogs

Get the layer manager from any composable, then open a dialog from a click handler:

```kotlin
val layers = LocalLayerManager.current

TextButton(Component.literal("Delete")) {
	layers.confirmDialog(
		title = Component.literal("Delete this?"),
		confirmText = Component.literal("Delete"),
		onConfirm = { delete() },
	) {
		Text(Component.literal("This can't be undone."))
	}
}
```

| Function | What it's for |
|---|---|
| `confirmDialog` | Confirm or cancel |
| `alertDialog` | A message with an OK button |
| `promptDialog` | Typing in a value. `validator` can reject it |
| `choiceDialog` | Picking one from a list |
| `wizardDialog` | Several pages with Back and Next |
| `modal` | Your own content |
| `push` | An overlay that doesn't block what's under it |

`modal` content can close itself with `dismiss()`:

```kotlin
layers.modal(alignment = Alignment.Center) {
	Panel {
		TextButton(Component.literal("Close")) { dismiss() }
	}
}
```

A wizard can stop people from moving on until a page is filled in:

```kotlin
var name = ""

layers.wizardDialog(
	pages = listOf(
		WizardPage(
			id = "name",
			title = Component.literal("Name"),
			validate = {
				if (name.isBlank()) WizardValidation.Blocked(Component.literal("Enter a name"))
				else WizardValidation.Valid
			},
		) {
			var text by remember { mutableStateOf(name) }
			BasicTextField(value = text, onValueChange = { text = it; name = it })
		},
		WizardPage("done", Component.literal("Done")) { Text(Component.literal("All set")) },
	),
	onFinish = { create(name) },
)
```

To put a wizard straight into a screen, use the `Wizard` composable.

## Animation

These move smoothly to a new value whenever the target changes:

```kotlin
val x = animateInt(if (expanded) 0 else -6)
val angle = animateFloat(
	targetValue = if (expanded) 90f else 0f,
	spec = AnimationSpec(durationMillis = 260.milliseconds, easing = Easings.OutBack),
)
```

`animatePulse` runs once each time its `key` changes, which is handy for making something flash. The easings are `Linear`, `OutCubic` and `OutBack`.

## Colours

```kotlin
val red = KColor.RED
val orange = KColor.ofRgb(0xFF8000)
val green = KColor.ofHsv(0.33f, 1f, 0.8f)

val argb: Int = orange.argb
val textColor: TextColor = orange.toTextColor()
```

There are also `ofArgb` for transparent colours, `ofDye` and `ofFormatting` for vanilla's, and `KGradient` for a blend of several.

## Drawing it yourself

`Layout` makes a widget from scratch. Give it a name, a way to measure itself, and a `Renderer`:

```kotlin
@Composable
fun Badge(text: String, modifier: Modifier = Modifier) {
	Layout(
		name = "Badge",
		measurePolicy = { _, _, constraints ->
			MeasureResult(constraints.minWidth.coerceAtLeast(40), constraints.minHeight.coerceAtLeast(12)) {}
		},
		renderer = object : Renderer {
			override fun render(
				node: UINode, x: Int, y: Int,
				guiGraphics: GuiGraphics, mouseX: Int, mouseY: Int, partialTick: Float,
			) = guiGraphics {
				fill(x, y, x + node.width, y + node.height, KColor.DARK_GRAY.argb)
				scissor(x, y, x + node.width, y + node.height) {
					drawString(requireMinecraftClient.font, text, x + 2, y + 2, KColor.WHITE.argb)
				}
			}
		},
		modifier = modifier,
	)
}
```

Inside `guiGraphics { }` you have `pose { }` and `scissor(...) { }`, which undo themselves at the end of the block.

If you only want a different look for an existing control, use the version ending in `Core`, such as `ButtonCore` or `SliderCore`. It handles the input and tells you whether it's hovered or pressed, and you draw the rest. For a new texture, a [theme](themes.md) is enough.

## Debug overlay

With a screen open, press Ctrl + Shift + D to outline every widget. Hold left Shift while it's on to see sizes and positions. Text you add with `Modifier.debug("...")` shows up there too.

You can also test screens automatically, see [GameTest](gametest.md#client-gametest-dsl).
