<p align="center">
  <img src="https://raw.githubusercontent.com/EngineHub/WorldEdit/master/worldedit-logo.svg" alt="WorldEdit" width="380">
</p>

# WorldEdit GTNH — Schematic Viewer

> **All standard [WorldEdit GTNH (`1.0.4`)](https://github.com/GTNewHorizons/worldedit-gtnh) features work identically**, plus an integrated **in-world 3D Schematic Viewer & Builder** for Minecraft 1.7.10 / [GT New Horizons](https://github.com/GTNewHorizons/GT-New-Horizons-Modpack).

Instead of pasting schematics blindly or running Schematica alongside WorldEdit, you can browse `.schematic` files or copy any wand selection, preview it live as a translucent 3D hologram, move/rotate/flip/slice it in-world, and build it with `//build` (with full `//undo` support).

Requires [GTNHLib](https://github.com/GTNewHorizons/GTNHLib).

---

## Download & Installation

1. Go to [**Releases**](https://github.com/S4ltyChipGuy/WorldEdit-GTNH-Schematic-Viewer/releases/latest) and download the main mod JAR (e.g. **`worldedit-1.0.4-schematic-viewer.1.jar`**).
   > Do **not** download `-dev`, `-dev-preshadow`, or `-sources` files.
2. Replace any existing `worldedit-*.jar` in your GTNH `mods/` folder:
   - **Singleplayer:** install on your client.
   - **Multiplayer:** install on **both client and server** (uses the `WEPreview` v2 network channel).
3. Place your `.schematic` files in `config/worldedit/schematics/` (configurable via `worldedit.cfg`).

---

## How to Use the Schematic Viewer (Step-by-Step)

### Workflow 1: Load & Build a Saved Schematic

#### Step 1 — Open the Schematic Browser (`Shift+V` or `//preview browse`)
Press **`Shift+V`** (or **`V`** when no preview is active) to browse all `.schematic` files in your schematics folder with live search and file sizes. Select a schematic and click **`Load & Preview`**.

![Step 1 — Schematic Browser](docs/images/schematic-viewer/01-schematic-browser.png)

#### Step 2 — Position, Rotate, Flip & Slice the 3D Hologram (`V` or `//preview gui`)
The schematic appears in-world as a translucent 3D hologram with a cyan bounding box and a gold placement corner marker. Press **`V`** to open the compact side control panel without obstructing your view:
- **Nudge X / Y / Z** by `±1` or `±10` (hold **`Shift`** for `×10` steps).
- **`Move Here`** snaps the structure's minimum corner straight to your current position.
- **`Rot -90°` / `Rot +90°` / `Flip E/W` / `Flip N/S` / `Reset Rot`** transform the hologram **in place** without shifting its corner away.
- **Layer slicing** (`All` / `Single` / `<= Y`), **Alpha** (`20%–100%`), **`Blocks` / `Wire`**, and **`Hide` / `Show`**.

![Step 2 — 3D Hologram Preview & Control Panel](docs/images/schematic-viewer/02-hologram-preview-controls.png)

#### Step 3 — Build In-World (`BUILD` or `//build [-as]`)
Toggle **`-a`** (skip air blocks) and **`-s`** (select built area afterwards) if needed, then click **`BUILD`** (or run `//build`). Large builds run smoothly across server ticks, can be undone with **`//undo`**, and automatically close the preview once finished.

![Step 3 — Built Schematic in World](docs/images/schematic-viewer/03-schematic-built.png)

---

### Workflow 2: Copy Any Section with the Wand & Reposition Visually

#### Step 1 — Select with `//wand` & Copy (`Copy Wand` or `//copy`)
Select two corners with the WorldEdit wand (`//wand`), then either click **`Copy Wand`** in the Schematic Browser (`Shift+V`) or run **`//copy`** / **`//cut`**. The copied area automatically activates as a live 3D preview.

![Step 4 — Wand Selection and Copy Wand](docs/images/schematic-viewer/04-wand-copy-selection.png)

#### Step 2 — Move to Your New Location & Click `Move Here` (`V`)
Fly or walk to where you want to place the copy, press **`V`**, and click **`Move Here`**. The hologram, displayed coordinates, and gold corner marker align directly to your current position, and you can fine-tune or rotate/flip in place.

![Step 5 — Wand Copy Repositioned with Move Here](docs/images/schematic-viewer/05-wand-copy-move-here-preview.png)

#### Step 3 — Click `BUILD` to Paste Exactly Where Previewed
Click **`BUILD`** (or run `//build [-as]`) to paste the copied structure at the exact preview coordinates. Click **`X`** at any time to dismiss the preview cleanly.

![Step 6 — Wand Copy Built at Exact Preview Position](docs/images/schematic-viewer/06-wand-copy-built.png)

---

## Controls, Commands & Configuration

### Keybinds
| Keybind | Action |
|---|---|
| **`V`** | Open Preview Controls (when a preview/clipboard is active) or Schematic Browser |
| **`Shift + V`** | Open Schematic Browser directly |
| *Toggle Preview* (unbound by default) | Show/hide the active hologram without clearing it (configurable in Minecraft Controls → *WorldEdit*) |

### New Commands
| Command | What it does |
|---|---|
| [`//preview`](docs/commands/preview.md) (`//prev`) | Toggle preview on/off, or open the browser when clipboard is empty |
| `//preview browse` / `//preview gui` | Open the Schematic Browser or Control Panel |
| `//preview here` | Snap the preview's minimum corner to your current position |
| `//preview move <dx> <dy> <dz>` | Shift the preview by relative block offsets |
| `//preview pos <x> <y> <z>` | Set the preview's minimum corner to exact world coordinates |
| `//preview on` / `//preview off` | Enable or dismiss the preview |
| [`//build [-as]`](docs/commands/build.md) | Paste the clipboard at the active preview position (`-a` skip air, `-s` select result) |

### Preview Configuration (`config/worldedit/worldedit.cfg`)
All options under the `preview` category are reloadable with `/we reload`:

| Option | Default | Description |
|---|---|---|
| `autoPreviewOnLoad` | `true` | Automatically activate the 3D preview after `//schem load` |
| `autoPreviewOnCopy` | `true` | Automatically activate the 3D preview after `//copy` or `//cut` |
| `maxPreviewBlocks` | `33554432` | Maximum bounding-box volume (32M blocks) sent as full 3D blocks; larger schematics fall back to wireframe |
| `defaultOpacity` | `70` | Default hologram opacity percentage (`20`–`100`) |

### Performance & Dedicated-Server Safety
- **Large structures (`200×200×200+`):** zero-air allocation in `BlockArrayClipboard`, cache-sequential `SchematicReader`, off-thread snapshot building, rate-limited chunked Netty transfers (`WEPreview` v2), and chunked `16×16×16` OpenGL display lists with frustum culling.
- **Modded block compatibility:** full EndlessIDs (24-bit block ID + 16-bit metadata) support, modded rotation hooks, and safe fallbacks around modded block render queries.
- **Dedicated-server safe:** zero client/OpenGL references in server/common classes.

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
