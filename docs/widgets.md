# Widgets

All of these are composables, so use them inside a [screen](gui.md). They take a `modifier`, and most controls also take `enabled`.

## Text

```kotlin
Text(Component.literal("White, with a shadow"))
Label(Component.literal("Dark, for light backgrounds"))
Text(Component.literal("Big"), fontScale = 2f, color = KColor.ORANGE)
```

`Text` and `Label` only differ in their default colour and shadow. The colours come from the [theme](themes.md).

## Buttons

```kotlin
TextButton(Component.literal("Save")) { save() }

Button(onClick = { save() }) {
	Row(horizontalArrangement = Arrangement.spacedBy(4)) {
		Icon(MyMod.MOD % "textures/gui/save.png", textureWidth = 16, textureHeight = 16)
		Text(Component.literal("Save"))
	}
}
```

`Clickable` is a button with no looks of its own. It can also handle the other mouse buttons, through `onAuxClick`.

## Switches and choices

```kotlin
var enabled by remember { mutableStateOf(true) }
Checkbox(checked = enabled) { enabled = it }
Switch(checked = enabled, onCheckedChange = { enabled = it })
```

You hold the value, and the widget tells you when it should change. That's true for every control here. If a checkbox won't stay checked, you've probably not stored the new value.

For one choice out of several, use radio buttons or a dropdown:

```kotlin
var mode by remember { mutableStateOf("fast") }

RadioGroup(
	options = listOf(
		RadioOption("fast", Component.literal("Fast")),
		RadioOption("safe", Component.literal("Safe")),
	),
	selected = mode,
	onSelected = { mode = it },
)

Dropdown(
	options = listOf(
		DropdownOption("fast", Component.literal("Fast")),
		DropdownOption("safe", Component.literal("Safe")),
	),
	selected = mode,
	onSelected = { mode = it },
	width = 100,
)
```

## Slider

A slider's value goes from 0 to 1. `steps` makes it snap:

```kotlin
var volume by remember { mutableStateOf(0.5f) }
Slider(
	value = volume,
	onValueChange = { volume = it },
	steps = 10,
	onValueChangeFinished = { save(volume) },
	modifier = Modifier.width(100),
)
```

`onValueChange` runs all the time while dragging. Use `onValueChangeFinished` for anything slow, or for sending the value to the server.

## Text fields

```kotlin
var name by remember { mutableStateOf("") }
BasicTextField(
	value = name,
	onValueChange = { name = it },
	maxLength = 32,
	modifier = Modifier.width(120),
)
```

Set `singleLine = false` for several lines. `TextField` is the same but works with a `TextFieldValue`, which also has the cursor and selection.

## Colour picker

```kotlin
var color by remember { mutableStateOf(HsvColor.from(KColor.CYAN)) }
ColorPicker(
	color = color,
	showAlphaBar = false,
	modifier = Modifier.size(180, 120),
	onColorChanged = { color = it },
)
```

Get the result with `color.toKColor()`.

## Progress, energy and fluids

```kotlin
ProgressBar(progress = 0.4f, modifier = Modifier.size(24, 8))
EnergyBar(energy = 400, capacity = 10_000, modifier = Modifier.size(12, 52))
FluidTank(
	fluid = FluidStack.create(Fluids.WATER, FluidStack.bucketAmount()),
	capacity = FluidStack.bucketAmount() * 4,
	modifier = Modifier.size(18, 52),
)
```

`ProgressBar` fills from left to right and `EnergyBar` from the bottom up. Change it with `direction`. `FluidTank` shows the fluid's own texture and colour.

These show whatever you pass in. For a value from the server, mark its field `@Sync` and read it with [`observeProperty`](gui.md#showing-synced-values):

```kotlin
val burnTime by observeProperty { 0 }
ProgressBar(progress = burnTime / 200f)

val tank by observeProperty<ArchieFluidStorage>()
tank?.let { FluidTank(fluid = it[0].getFluid(), capacity = FluidStack.bucketAmount() * 4) }
```

## Images and lines

```kotlin
Icon(MyMod.MOD % "textures/gui/gear.png", size = 16, textureWidth = 16, textureHeight = 16)
HorizontalDivider(modifier = Modifier.width(100))
Spacer(Modifier.height(8))
```

`Icon` draws a square piece of a texture. `Texture` draws any part of one. Both assume a 256×256 image unless you say otherwise.

## Panels

`Panel` is a background with some padding. `variant = "inset"` makes it look sunken:

```kotlin
Panel(contentWidth = 120) {
	Panel(variant = "inset") {
		Label(Component.literal("Inside"))
	}
}
```

`Surface` is the same thing without the padding. `ContainerPanel` adds the player's inventory underneath, for [container screens](gui.md#container-screens).

`Collapsible` hides its content until you click the title:

```kotlin
Collapsible(Component.literal("Advanced"), initiallyExpanded = false) {
	Text(Component.literal("Hidden at first"))
}
```

`Tinted` colours everything inside it. The colour is a function, so it can change every frame.

## Scrolling

Give `Scrollable` a size, and it scrolls whatever doesn't fit:

```kotlin
Scrollable(modifier = Modifier.size(120, 80)) {
	Column {
		repeat(50) { Text(Component.literal("Line $it")) }
	}
}
```

To scroll from code, make the state yourself with `rememberScrollableState()` and pass it in.

## Tabs

```kotlin
TabPanel {
	tab("general", Component.literal("General")) {
		Text(Component.literal("General settings"))
	}
	tab("advanced", Component.literal("Advanced")) {
		Text(Component.literal("Advanced settings"))
	}
}
```

| Widget | What it looks like |
|---|---|
| `TabContainer` | A tab bar with the content under it |
| `TabPanel` | The tabs are attached to a panel |
| `TabContainerPanel` | Like `TabPanel`, with the player's inventory below |

Tabs can have an `icon`, and `enabled = false` greys one out.

## Tables

```kotlin
Table(
	columns = listOf(
		TableColumn(Component.literal("Item")),
		TableColumn(Component.literal("Amount"), alignment = Alignment.End),
	),
	columnSpacing = 8,
) {
	row({ Text(Component.literal("Iron")) }, { Text(Component.literal("64")) })
	row({ Text(Component.literal("Gold")) }, { Text(Component.literal("8")) })
}
```

Columns are as wide as their widest cell unless you set `width`.

## Canvas and trees

`PannableCanvas` is an area you can drag around and zoom. `NodeTreeView` draws connected nodes on one. Both are on the [Node trees](node-trees.md) page.
