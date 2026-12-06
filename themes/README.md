# Qboard themes

This folder holds community keyboard themes. Every `.json` file here is
built into the app, so it appears in **Settings → Themes** after the next
release. Anyone can also import a theme file on their phone with
**Settings → Themes → Import theme file**. No internet permission is
needed.

## Using a theme

1. Download a `.json` file from this folder to your phone. On GitHub, open the
   file and tap **Download raw file**.
2. In Qboard, open **Settings → Themes → Import theme file** and pick it.
3. The theme is applied straight away. Tap any theme card to switch, and
   long-press an imported theme to delete it.

## Theme format

A theme is a small JSON file:

```json
{
  "format": "qboard-theme",
  "version": 1,
  "name": "Midnight",
  "author": "Your name",
  "license": "CC0-1.0",
  "colors": {
    "background": "#0F172A",
    "key": "#1E293B",
    "keyPressed": "#334155",
    "functionKey": "#141C2E",
    "functionKeyPressed": "#1E293B",
    "keyText": "#F1F5F9",
    "keyHint": "#94A3B8",
    "accent": "#38BDF8",
    "keyShadow": "#99000000",
    "popup": "#273449"
  },
  "shape": { "keyRadius": 7, "keyGap": 3, "shadow": true }
}
```

| Field | Required | Meaning |
|---|---|---|
| `format` | yes | Always `"qboard-theme"` |
| `version` | no | Format version, currently `1` |
| `name` | yes | Shown in the gallery (up to 40 characters) |
| `author`, `license` | no | Shown in the gallery and used for credit |
| `colors.background` | yes | Keyboard and Q Bar background |
| `colors.key` | yes | Letter keys |
| `colors.keyText` | yes | Key labels and icons |
| `colors.keyPressed` | no | Letter key while pressed (default: derived from `key`) |
| `colors.functionKey` | no | Shift, Delete, Return, 123, arrows and other function keys (default: derived) |
| `colors.functionKeyPressed` | no | Function key while pressed (default: `key`) |
| `colors.keyHint` | no | Small secondary labels on keys (default: faded `keyText`) |
| `colors.accent` | no | Q button, active toggles, caps-lock outline, popup selection (default: amber) |
| `colors.keyShadow` | no | 1dp shadow under each key |
| `colors.popup` | no | Key-press preview and long-press popup (default: `key`) |
| `shape.keyRadius` | no | Key corner radius in dp, 0 to 24 (default 5) |
| `shape.keyGap` | no | Space around each key in dp, 0 to 8 (default 2.5) |
| `shape.shadow` | no | Draw the key shadow (default `true`) |

Colours are `#RRGGBB` or `#AARRGGBB`. Unknown fields are ignored, so themes
stay compatible with future versions. Files must be under 64 KB.

## Contributing a theme

1. Copy an existing theme, rename the file (lowercase, `_` instead of spaces),
   and change the colours.
2. Check that text stays readable on keys and that pressed keys stand out.
3. Use a licence that lets everyone reuse the theme. `CC0-1.0` is recommended.
4. Open a pull request that adds your `.json` file, ideally with a screenshot.

The starter themes in this folder are released under CC0 1.0 (public domain).
