# Node trees

`NodeTreeView` draws nodes joined by lines, for things like skill trees, quest maps and machine networks. Players can drag the view around and zoom.

## A tree from your own data

If you already have a class for your nodes, tell it how to find the children:

```kotlin
class Skill(val name: String, val unlocked: Boolean, val children: List<Skill> = emptyList())

@Composable
fun SkillTree(root: Skill) {
	NodeTreeView(
		roots = listOf(root),
		children = { it.children },
		connectorStyle = { if (it.unlocked) ConnectorStyle.SOLID else ConnectorStyle.DASHED },
		modifier = Modifier.size(200, 120),
	) { skill ->
		NodeFrame(obtained = skill.unlocked) {
			Text(Component.literal(skill.name))
		}
	}
}
```

The nodes are arranged for you, one column for each level.

If a node can be reached in more than one way, it's drawn once for each. Pass `dedupe = true` to draw it once with several lines going into it. By default nodes are the same if they're equal. Use `key` to compare something else.

## Building a tree in code

`rememberTree` is a small DSL for when you don't have such a class. First say what a node holds:

```kotlin
@Serializable
data class Quest(val title: String, val done: Boolean)

class QuestBuilder(id: String) : NodeBuilder<String, Quest, QuestBuilder>(id) {
	var title = id
	var done = false
	override fun build() = Quest(title, done)
}
```

Then declare the nodes:

```kotlin
val quests = rememberTree(::QuestBuilder) {
	node("wood") {
		title = "Getting Wood"
		done = true
		children {
			node("tools") { title = "Tools" }
			node("smelting") {
				title = "Smelting"
				dependsOn("tools")
			}
		}
	}
}

NodeTreeView(quests, modifier = Modifier.size(200, 120)) { node ->
	NodeFrame(variant = "task", obtained = node.data.done) {
		Text(Component.literal(node.data.title))
	}
}
```

`dependsOn` draws a line from another node as well as the parent. It can name a node that's declared later.

Look a node up with `quests["tools"]`. Changing its `data`, `children` or `parents` updates the view.

`tree` does the same outside a composable. `saveToTag()` and `loadTree(tag, ::QuestBuilder)` convert a tree to NBT and back, as long as the ids and data are serializable.

## Frames

`NodeFrame` is a border in the style of vanilla advancements. `variant` is `"task"`, `"goal"` or `"challenge"`, and `obtained` picks the finished look. Give it `onClick` to make it a button. You don't have to use it, since a node can be any composable.

## Lines and layout

Each of these is a function of the node, so they can all be different:

| Parameter | Choices |
|---|---|
| `connectorStyle` | `SOLID`, `DOTTED`, `DASHED`, `ARROW`, `DISCONNECTED` |
| `connectorShape` | `ELBOW`, `SPLINE` |
| `connectorAnimation` | `NONE`, `FLOWING` |
| `connectorDirection` | `CHILD_TO_PARENT`, `PARENT_TO_CHILD` |
| `connectorColor`, `connectorThickness` | Any colour or width |
| `nodeAnimation` | `NONE`, `BLINKING`, `DISABLED` |
| `visible` | Return `false` to hide a node but keep its place |

A line belongs to the node at its child end. If one node has several lines that should look different, use `connectorColorAt` and `connectorAnimationAt`, which get both ends.

For the whole view, `rootAlignment` puts the roots at the start or the end, and `columnGap` and `rowGap` set the spacing.

## The canvas

`NodeTreeView` is built on `PannableCanvas`, which you can use for anything:

```kotlin
val canvas = rememberPannableCanvasState()

PannableCanvas(
	state = canvas,
	backgroundLayers = CanvasLayer.endPortal(),
	modifier = Modifier.size(200, 120),
) {
	Text(Component.literal("Drag me"))
}
```

The state has `panX`, `panY`, `zoom` and `fullscreen`. There's a full-screen button in the corner, which you can turn off with `fullscreenButton = false`.

`backgroundLayers` are tiled textures that can move at different speeds. `CanvasLayer.endPortal()` is the End portal effect. `NodeTreeView` takes `state` and `backgroundLayers` too.

## Letting players edit the graph

Pass a `NodeGraphEditing` to make nodes movable and connectable. It doesn't keep any data itself. It asks you where things are and tells you what the player did:

```kotlin
val positions = remember { mutableStateMapOf<Machine, NodeOffset>() }

NodeTreeView(
	roots = machines,
	children = { it.outputs },
	dedupe = true,
	editing = NodeGraphEditing(
		positionOf = { positions[it] },
		onNodeMoved = { machine, x, y -> positions[machine] = NodeOffset(x, y) },
		ports = true,
		canConnect = { from, _, to, _ -> from != to },
		onConnect = { from, _, to, _ -> link(from, to) },
	),
	modifier = Modifier.size(300, 200),
) { machine ->
	Panel { Text(Component.literal(machine.name)) }
}
```

A node with no position is placed automatically. With `ports = true`, nodes get sockets that players drag lines between. You choose how many with `inputCount` and `outputCount`, and what they look like with `portShape`, `portColor`, `portLabel` and `portTooltip`.

For removing a line, set `producerAt` so the view knows what's plugged in where, and handle `onDisconnect`. `isSelected` and `onBoxSelect` are for selecting several nodes at once.
