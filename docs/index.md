# Archie

Archie is a library for writing Minecraft mods in Kotlin. It works on Fabric and NeoForge for Minecraft 1.21.1, and uses [Architectury](https://docs.architectury.dev/) so most of your code can be shared between them.

New here? Start with [Getting started](getting-started.md). It covers the Gradle setup and builds a small block with an inventory and a screen.

## Guides

**Content**

| Guide | What it covers |
|---|---|
| [Registries](registries.md) | Registering blocks, items, block entities and creative tabs |
| [Serialization](serialization.md) | Saved fields for block entities and items, syncing them, data attachments, codecs |
| [Storage](transfer.md) | Item, fluid and energy storage, and letting other mods use it |
| [Networking](networking.md) | Sending packets |
| [Config](config.md) | Config files and their settings screen |

**Screens**

| Guide | What it covers |
|---|---|
| [Screens and layout](gui.md) | Screens, container menus, layout, modifiers, input, dialogs |
| [Widgets](widgets.md) | Every built-in widget |
| [Themes](themes.md) | Dark mode, and changing how widgets look |
| [Node trees](node-trees.md) | Skill trees, quest maps and node editors |

**Resources**

| Guide | What it covers |
|---|---|
| [Reload listeners](resource-packs.md) | Loading your own files from resource packs and data packs |
| [Models and shaders](models.md) | Models built in code, custom model loaders, core shaders |

**Development**

| Guide | What it covers |
|---|---|
| [Data generation](datagen.md) | Models, translations, recipes, tags and load conditions |
| [GameTest](gametest.md) | Testing on a server, and testing screens in a real client |
| [Events](events.md) | The hooks behind data generation and GameTest |
| [Utilities](utilities.md) | Small helpers for ids, text, sides and properties |

The **API** section of this site lists every class and function.

## Project status

Archie is still in development and only has snapshot builds, so things can change between them. If a guide is wrong or something doesn't work, please [open an issue](https://github.com/kernel-panic-codecave/Archie/issues).
