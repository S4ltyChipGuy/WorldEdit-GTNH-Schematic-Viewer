# `//preview`

View, move, rotate, flip, and inspect a 3D preview of a schematic or clipboard before building it with [`//build`](build.md).

## Usage

```
//preview
//preview [on]
//preview [off]
//preview [gui]
//preview [browse]
//preview [clipboard]
//preview [here]
//preview [move <dx> <dy> <dz>]
//preview [pos <x> <y> <z>]
```

Also typed: `//prev`

## Subcommands

| Subcommand | What it does |
|---|---|
| `//preview` | Toggle the preview on/off, or open the schematic browser when your clipboard is empty. |
| `on` | Show a preview of your current clipboard at your placement position. |
| `off` | Hide and clear the active preview. |
| `gui` | Open the schematic viewer GUI (browser or control panel). |
| `browse` | Open the schematic browser window to pick, load, or rename schematics. |
| `clipboard` | Open the session-only Clipboard History GUI with interactive 3D miniature previews and raw `.schematic` export. |
| `here` | Move the active preview anchor to your current placement position. |
| `move <dx> <dy> <dz>` | Shift the active preview anchor by the given block offsets. |
| `pos <x> <y> <z>` | Place the active preview anchor at the exact coordinates `(x, y, z)`. |

## Examples

| Command | What it does |
|---|---|
| `//preview browse` | Open the schematic selector window. |
| `//preview clipboard` | Open your session clipboard history and 3D miniature viewer. |
| `//preview gui` | Open the preview movement/rotation control panel. |
| `//preview move 10 0 -5` | Shift the preview 10 blocks East and 5 blocks North. |
| `//preview here` | Snap the preview back to where you stand. |

Copying or cutting a wand selection (`//copy`, `//cut`, or `Copy Wand`) adds it to your **session-only clipboard history** (cleared on world/server exit; loaded `.schematic` files are not added) and activates the 3D preview automatically when `autoPreviewOnCopy` is enabled in `worldedit.cfg`. Press `V` to open the unified 4-tab GUI (`Schematic` | `Clipboard` | `Shapes` | `Brush`) — or `Shift+V` to open the schematic browser directly — where you can inspect, rotate, brush, rename, or export raw copies to `.schematic` (ignoring later preview rotations/flips).

[All commands](../README.md)
