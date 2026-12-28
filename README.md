<p align="center">
  <img src="https://raw.githubusercontent.com/EngineHub/WorldEdit/master/worldedit-logo.svg" alt="WorldEdit" width="380">
</p>

# WorldEdit GTNH — Schematic Viewer

> **All standard [WorldEdit GTNH (`1.0.4`)](https://github.com/GTNewHorizons/worldedit-gtnh) features work identically**, plus a unified 4-tab **`V`** interface featuring an **in-world 3D Schematic Viewer & Builder**, **Session Clipboard History & Interactive 3D Miniature Viewer (`Clipboard`)**, **Native Blocky Voxel 3D Selection CUI (`Shapes`)**, a **Searchable GTNH Block Picker (`19,549+` blocks)**, and a **Redesigned Live Brush Panel (`Brush`)** for Minecraft 1.7.10 / [GT New Horizons](https://github.com/GTNewHorizons/GT-New-Horizons-Modpack).

Instead of pasting schematics blindly, losing earlier wand copies, juggling external selection mods, or memorizing modded block IDs, everything lives in one clean, lightweight 4-tab GUI — with full `//undo` support and sparse `16×16×16` storage for massive bases.

Requires [GTNHLib](https://github.com/GTNewHorizons/GTNHLib).

---

## Download & Installation

1. Go to [**Releases**](https://github.com/S4ltyChipGuy/WorldEdit-GTNH-Schematic-Viewer/releases/latest) and download the main mod JAR (e.g. **`worldedit-1.0.4-schematic-viewer.3.jar`**).
   > Do **not** download `-dev`, `-dev-preshadow`, or `-sources` files.
2. Replace any existing `worldedit-*.jar` in your GTNH `mods/` folder:
   - **Singleplayer:** install on your client.
   - **Multiplayer:** install on **both client and server** (uses the `WEPreview` **protocol v6** network channel).
3. Place your `.schematic` files in `config/worldedit/schematics/` (configurable via `worldedit.cfg`).

---

## Clipboard History, 3D Miniature Viewer & Schematic Management (`v1.0.4.3`)

The unified GUI now includes a dedicated **`Clipboard`** tab (**`Schematic`** | **`Clipboard`** | **`Shapes`** | **`Brush`**) — also accessible directly via **`//preview clipboard`**:

- **Session-only history:** Every completed `//copy`, `//cut`, and **`Copy Wand`** action is automatically tracked for your current play session (loaded `.schematic` files are **not** added). History clears automatically when you exit your world or disconnect from the server.
- **Interactive 3D miniature viewport:** Preview any history entry right inside the GUI using real Minecraft block textures — drag to orbit, scroll to zoom, right-click to reset the camera, and toggle frame-rate-independent auto-**`Spin`**. Large copies are automatically downsampled to `<= 48×48×48` for smooth viewing.
- **Quick actions & keyboard navigation:** Step through copies with `↑`/`↓` (`Enter` launches **`Preview 3D`**), double-click any row, or use 1-click **`Preview 3D`**, **`Use Brush`** (opens **`Brush`** pre-selected to **`Clipbrd`**), **`Rename`**, **`Pin`** (protected from eviction & `Clear`), **`Del`**, and **`Clear`** (removes unpinned entries only).
- **Save raw copy to `.schematic`:** Click **`Save .schem`** in **`Clipboard`** (or **`Save`** in the preview controls panel) to export the **original un-rotated copy** (ignoring later preview rotations/flips) with a custom filename and a two-step **`Overwrite!`** confirmation guard (click **`Overwrite!`** or press `Enter` twice).
- **Rename existing `.schematic` files:** Use the inline **`Rename`** button directly inside the **Schematic Browser**, complete with automatic re-selection and the same **`Overwrite!`** confirmation guard.

---

## Feature Tour — Unified GUI & Visual Tools

This tour walks through the core screens (introduced in `v1.0.4.2`, now joined by the **`Clipboard`** tab in `v1.0.4.3`).

### 1. Unified Schematic Browser (`V` / `Shift+V`)
Press **`Shift+V`** (or **`V`** when no preview is active) to open the **Schematic Browser**, topped with the unified tab bar (**`Schematic`** | **`Clipboard`** | **`Shapes`** | **`Brush`** in `v1.0.4.3`). Browse all `.schematic` files in your folder with live search, file sizes (including massive bases like `CompleteBase_AntiGTNH_worldedit`), **`Refresh`**, and quick buttons for **`Load & Preview`**, **`Copy Wand`**, **`Rename`** (`v1.0.4.3`), and **`Controls`**.

![1 — Unified Schematic Browser with Schematic, Shapes, and Brush tabs](docs/images/v1.0.4.2/01-unified-schematic-browser.png)

### 2. Shapes Tab — Native Blocky Voxel 3D Selection CUI
Switch to the **`Shapes`** tab to dock a compact control panel on the left side of the screen. Pick any of the **7 `//sel` modes** (`Cuboid`, `Extend`, `Sphere`, `Ellips.`, `Cylinder`, `Poly 2D`, `Convex`), see your active selection status (`Blocky voxel CUI active`), toggle visual options (**`Style: Grid+Tint`**, **`Hint: Filled`**, **`Live: ON`**, **`CUI: ON`**), enter or **`Pick`** a block/pattern, and run 1-click actions (**`Fill`**, **`Hollow`**, **`Clear`**, **`Copy -> 3D`**, **`Undo`**, **`Desel`**).

![2 — Shapes tab with native blocky voxel 3D selection CUI controls](docs/images/v1.0.4.2/02-shapes-tab-cui.png)

### 3. Full Searchable GTNH Block Picker (`Pick`)
Click **`Pick`** in either **`Shapes`** or **`Brush`** to open the **`Pick Shape Block (GTNH)`** visual grid. It lists **every registered vanilla and GTNH modded block and sub-block** (`19,549` blocks across `435` pages in this GTNH instance) with instant search by name, mod ID, or numeric `ID:meta`, mouse-wheel scrolling, hover tooltips, **`+Mix`** / `Shift+Click` for multi-block weighted mixes, and **`Air (0)`** / **`Held`** quick buttons.

![3 — Searchable visual GTNH Block Picker showing 19,549 blocks across 435 pages](docs/images/v1.0.4.2/03-gtnh-block-picker.png)

### 4. Live Block Preview for Any Vanilla or GTNH ID
Once you select a block from the picker or type any ID/name directly into the input box (for example **`2101:15`**), the preview bar underneath immediately shows the **real rendered block icon**, its localized GTNH name (**`Cubits`**), and **`ID 2101:15`** — so you always see exactly what block you are about to place without memorizing IDs.

![4 — Shapes tab showing live icon, name (Cubits), and ID 2101:15 preview](docs/images/v1.0.4.2/04-shapes-live-block-preview.png)

### 5. Advanced Brush Panel & Live Aim Preview
Switch to the **`Brush`** tab to configure any brush visually with automatic live in-world aim preview:
- **8 tools (2×4):** `Sphere`, `Cylinder`, `Cuboid`, `Erase` (1-click air brush), `Smooth`, `Gravity`, `Exting.` (extinguish fire), and `Clipbrd` (plus automatic preview for `//tool lrbuild`).
- **Size & shape controls:** `Filled` / `Hollow` toggle, radius (`R`), and height / smoothing iterations.
- **`Paint Block (what to place)`:** live icon + name + `ID:meta` preview (here **`20`** → **`Glass (20:0)`**), **`Pick`** button, and 1-click **`Air`** button.
- **`Target Filter / Mask (replaces)`:** 4 plain-English 1-click presets (**`All`**, **`Air Only`**, **`Non-Air`**, **`Custom`**) with **`ONLY`** / **`NOT !`** invert toggle, **`Pick`** button, and a live plain-English explanation line (`Replaces ALL blocks (air + solid)`).
- **Preview & bind controls:** **`Ghost+Grid`** style cycle, **`Prev:ON`**, **`A:55%`** opacity cycle (`35% / 55% / 75% / 90%`), reach **`R:250`**, and **`Apply / Bind`**, **`Undo`**, **`Unbind`**.
- When **`Clipbrd`** is selected, dedicated **`Skip Air`** (`-a`) and **`Pos: Centered / CopyOrigin`** (`-p`) toggles appear, and the clipboard brush renders its **actual 3D blocks** in-world.

![5 — Redesigned Brush panel with 8 tools, live Glass (20:0) preview, and Target Filter presets](docs/images/v1.0.4.2/05-advanced-brush-panel.png)

---

## In-World 3D Hologram & Wand-Copy Workflows

### Workflow 1: Position, Transform & Build a Schematic

#### Position, Rotate, Flip & Slice (`V` or `//preview gui`)
After clicking **`Load & Preview`** in the Schematic Browser, the schematic appears in-world as a translucent 3D hologram with a cyan bounding box and a gold placement corner marker. Press **`V`** to nudge X/Y/Z (`±1` or `±10` with `Shift`), snap with **`Move Here`**, rotate/flip **in place**, slice by layer (`All` / `Single` / `<= Y`), adjust **Alpha**, switch between **`Blocks`** and **`Wire`**, or **`Save`** the raw copy as a `.schematic`.

![In-World 3D Hologram Preview & Control Panel](docs/images/schematic-viewer/02-hologram-preview-controls.png)

#### Build In-World (`BUILD` or `//build [-as]`)
Toggle **`-a`** (skip air blocks) and **`-s`** (select built area afterwards) if needed, then click **`BUILD`** (or run `//build`). Large builds run smoothly across server ticks, support **`//undo`**, and automatically close the preview once finished.

![Built Schematic in World](docs/images/schematic-viewer/03-schematic-built.png)

---

### Workflow 2: Copy Any Section with the Wand & Reposition Visually

#### Step 1 — Select with `//wand` & Copy (`Copy Wand` or `//copy`)
Select two corners with the WorldEdit wand (`//wand`), then click **`Copy Wand`** in the Schematic Browser (`Shift+V`) or **`Clipboard`** tab, or run **`//copy`** / **`//cut`**. The copied area is added to your session history and activates automatically as a live 3D preview.

![Wand Selection and Copy Wand](docs/images/schematic-viewer/04-wand-copy-selection.png)

#### Step 2 — Move to Your New Location & Click `Move Here` (`V`)
Fly or walk to where you want to place the copy, press **`V`**, and click **`Move Here`**. The hologram, displayed coordinates, and gold corner marker align directly to your current position.

![Wand Copy Repositioned with Move Here](docs/images/schematic-viewer/05-wand-copy-move-here-preview.png)

#### Step 3 — Click `BUILD` to Paste Exactly Where Previewed
Click **`BUILD`** (or run `//build [-as]`) to paste the copied structure at the exact preview coordinates. Click **`X`** at any time to dismiss the preview cleanly.

![Wand Copy Built at Exact Preview Position](docs/images/schematic-viewer/06-wand-copy-built.png)

---

## Controls, Commands & Configuration

### Keybinds
| Keybind | Action |
|---|---|
| **`V`** | Open Preview Controls (when a preview/clipboard is active) or the unified 4-tab GUI |
| **`Shift + V`** | Open the Schematic Browser directly |
| *Toggle Preview* (unbound by default) | Show/hide the active hologram without clearing it (configurable in Minecraft Controls → *WorldEdit*) |

### Preview & Build Commands
| Command | What it does |
|---|---|
| [`//preview`](docs/commands/preview.md) (`//prev`) | Toggle preview on/off, or open the browser when clipboard is empty |
| `//preview browse` / `//preview gui` | Open the Schematic Browser or Control Panel |
| `//preview clipboard` | Open the session-only Clipboard History & 3D Miniature Viewer |
| `//preview here` | Snap the preview's minimum corner to your current position |
| `//preview move <dx> <dy> <dz>` | Shift the preview by relative block offsets |
| `//preview pos <x> <y> <z>` | Set the preview's minimum corner to exact world coordinates |
| `//preview on` / `//preview off` | Enable or dismiss the preview |
| [`//build [-as]`](docs/commands/build.md) | Paste the clipboard at the active preview position (`-a` skip air, `-s` select result) |

### Configuration (`config/worldedit/worldedit.cfg`)
All options under `preview` and `cui` are reloadable with `/we reload`:

#### `preview`
| Option | Default | Description |
|---|---|---|
| `autoPreviewOnLoad` | `true` | Automatically activate the 3D preview after `//schem load` |
| `autoPreviewOnCopy` | `true` | Automatically activate the 3D preview after `//copy` or `//cut` |
| `maxPreviewBlocks` | `67108864` | Maximum **non-air** block count sent as full 3D blocks (`0` = unlimited, up to **1B** bounding-box volume via sparse sections); larger schematics fall back to wireframe |
| `defaultOpacity` | `70` | Default hologram opacity percentage (`20`–`100`) |
| `maxClipboardHistory` | `15` | Maximum unpinned wand-copy entries kept per play session |
| `maxClipboardHistoryBlocks` | `16777216` | Maximum total unpinned non-air blocks kept in session clipboard history (`0` = unlimited) |

#### `cui`
| Option | Default | Description |
|---|---|---|
| `enableNativeCui` | `true` | Enable built-in blocky voxel 3D selection preview |
| `autoHideIfExternalCui` | `true` | Auto-hide built-in selection preview when external WorldEditCUI is installed |
| `liveCursorPreview` | `true` | Show live dynamic blocky preview while aiming before confirming the second wand click |
| `defaultVisualStyle` | `2` | Default selection CUI style (`0` = Grid, `1` = Tint, `2` = Grid+Tint) |
| `maxVoxelSurfaceBlocks` | `65536` | Maximum voxel surface cells emitted before coarse block stepping is used (`1024`–`262144`) |
| `enableBrushPreview` | `true` | Enable live blocky voxel and ghost-block preview for bound brushes and `lrbuild` |
| `defaultBrushVisualStyle` | `2` | Default brush preview style (`0` = Grid, `1` = Ghost, `2` = Ghost+Grid) |
| `brushGhostOpacity` | `55` | Default opacity percentage (`15`–`95`) for translucent ghost blocks in the live brush preview |

### Performance & Modded GTNH Compatibility
- **Huge bases (`200×200×200` to `600×600×600+`):** sparse `16×16×16` section storage + Codec v2 (`WEPreview` v6) skips empty air sections completely in RAM, on the wire, and during meshing, supporting up to **1 billion** bounding-box volume and `32,768` non-empty sections.
- **Cleaner in-world visuals:** real 3D block previews for `ClipboardBrush` (`PacketBrushClipboard`, up to `262,144` non-air blocks, tick-drain restored in `v1.0.4.3`), per-side fallback textures (`block.getIcon(side, meta)`) for GTNH modded blocks whose custom renderer fails without a `TileEntity`, subtle `GHOST_GRID` outlines, and automatic hiding of Selection CUI over active schematic previews when not holding the wand.
- **EndlessIDs & dedicated-server safe:** full 24-bit block ID + 16-bit metadata support, modded rotation hooks, and zero client/OpenGL references in server/common classes.

---

## All Standard WorldEdit GTNH Features Included

Everything from upstream [GTNewHorizons/worldedit-gtnh (`1.0.4`)](https://github.com/GTNewHorizons/worldedit-gtnh) remains unchanged and fully functional:

- **Big edits don't freeze the server:** large `//set`, `//copy`, `//paste`, `//undo`, and `//regen` jobs run across ticks within a time budget, with [`//cancel`](docs/commands/cancel.md) and background schematic loading.
- **Restore from ServerUtilities backups:** [`//restore`](docs/commands/restore.md) and [`//snapshot`](docs/commands/snapshot.md) work directly with ServerUtilities backups.
- **Modded world generation (`//regen`):** regenerates chunks with the world's own generator (including RWG) without disturbing blocks outside your selection.
- **Made for modded blocks:**
  - **Tile entities:** GregTech machines, chests, and inventories copy, paste, and undo cleanly without spilling items.
  - **EndlessIDs:** block IDs and metadata above vanilla limits work (e.g. `//set 3034:824`).
  - **GregTech machines:** GT5U machine IDs work in patterns, masks, `//set`, `//replace`, and `//count` (e.g. `//set 2417:38`).
  - **Attached blocks & rotation:** ForgeMultipart/AE2 cables, ProjectRed gates, ArchitectureCraft, and Carpenter's Blocks place and rotate properly.
  - **Modded fluids, plants & terrain:** supported by `//drain`, brushes, and `//smooth -n`.
- **Safe on a server:** compact capped undo history, ServerUtilities rank [permissions](docs/permissions.md), and tagged [`//wand`](docs/commands/wand.md) so normal wooden axes stay tools.
- **Modern Brigadier commands:** tab completion for all commands and full documentation in [`docs/README.md`](docs/README.md).

---

## Documentation & Credits

- **All Commands:** [docs/README.md](docs/README.md)
- **Configuration:** [docs/configuration.md](docs/configuration.md)
- **Permissions:** [docs/permissions.md](docs/permissions.md)
- **Upstream Project:** Forked from [GTNewHorizons/worldedit-gtnh](https://github.com/GTNewHorizons/worldedit-gtnh) (originally [EngineHub/WorldEdit](https://github.com/EngineHub/WorldEdit/tree/forge-archive/1.7.10)).
- **License:** GNU Lesser General Public License v3.0 (LGPL-3.0).
