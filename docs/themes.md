# Themes

A theme sets the textures and text colours of every widget inside it. Archie comes with two, one that looks like Java Edition and one that looks like Bedrock.

```kotlin
Theme {
	// Java, light
}

Theme(mode = ThemeVariants.DARK) {
	// Java, dark
}

Theme(type = "bedrock") {
	// Bedrock
}
```

Put it around your whole screen. You can also nest one inside another to change part of it. The current theme is in `LocalTheme.current`, for example if you want to use its text colours.

## Changing textures with a resource pack

Theme files are ordinary resources, so a resource pack can replace any of them. They're in:

```
assets/archie/archie_themes/<type>/<widget>.json
assets/archie/archie_themes/<type>/<mode>/<widget>.json
```

`<type>` is `java` or `bedrock`. The second path is for a mode such as `dark`. Any widget without a file for that mode uses the first.

A button looks like this:

```json
{
  "states": {
    "default": {
      "texture": "mypack:button",
      "texture_size": { "width": 200, "height": 20 },
      "width": 200,
      "height": 20
    },
    "focused": { "texture": "mypack:button_hovered" },
    "disabled": { "texture": "mypack:button_disabled" }
  }
}
```

The texture is a GUI sprite, so `mypack:button` is the file `assets/mypack/textures/gui/sprites/button.png`. To make it stretch properly, add a `.mcmeta` file with nine-slice scaling, the same as for vanilla sprites.

`default` is required. The other states only need what's different from it:

| State | When |
|---|---|
| `default` | Normally |
| `focused` | Hovered, or selected with the keyboard |
| `clicked` | Pressed, or switched on |
| `clicked_and_focused` | Both |
| `disabled` | It can't be used |
| `obtained`, `unobtained` | For [node frames](node-trees.md#frames) |

Files can also have:

- `u` and `v` in a state, if the texture is part of a bigger image
- `min_size`, the smallest the widget may be
- `content_padding`, the space around its content
- `variants`, other versions of the widget, each with its own states. `Panel(variant = "inset")` uses the `inset` variant of `surface`

### Widget names

`button`, `checkbox`, `small_checkbox`, `energy_bar`, `fluid_tank`, `node_frame`, `progress_bar`, `radio`, `slider`, `slider_fill`, `slider_handle`, `slot`, `surface`, `switch_thumb`, `switch_track`, `tab_game`, `tab_menu`, `text_field`

## Making your own theme

Put the files in your own namespace and pass it to `Theme`:

```kotlin
Theme(type = "steampunk", namespace = MyMod.MOD_ID) {
	// uses assets/mymod/archie_themes/steampunk/
}
```

You'll need a file for each widget you use. The easiest way to start is to copy Archie's.

Add a manifest next to the folder, as `archie_themes/steampunk.theme.json`, to say which modes the theme has:

```json
{
  "variants": ["", "dark"],
  "default_variant": "",
  "aliases": { "night": "dark" }
}
```

`""` is the theme's normal look. Asking for a mode that isn't listed gives you `default_variant`, and `aliases` are other names for the same mode.

## Using theme textures in your own widgets

`Panel` and `Surface` can draw any widget from the theme, including ones you've added:

```kotlin
Surface(texture = "gauge", variant = "large") {
	// uses gauge.json from the current theme
}
```
