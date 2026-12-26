/*
 * WorldEdit, a Minecraft world manipulation toolkit
 * Copyright (C) sk89q <http://www.sk89q.com>
 * Copyright (C) WorldEdit team and contributors
 * This program is free software: you can redistribute it and/or modify it
 * under the terms of the GNU Lesser General Public License as published by the
 * Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 * This program is distributed in the hope that it will be useful, but WITHOUT
 * ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or
 * FITNESS FOR A PARTICULAR PURPOSE. See the GNU Lesser General Public License
 * for more details.
 * You should have received a copy of the GNU Lesser General Public License
 * along with this program. If not, see <http://www.gnu.org/licenses/>.
 */

package com.sk89q.worldedit.forge.gui;

import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;

import org.lwjgl.input.Keyboard;

import com.sk89q.worldedit.forge.gui.ClientBlockCatalog.ResolvedToken;
import com.sk89q.worldedit.forge.preview.SelectionSnapshot;
import com.sk89q.worldedit.forge.preview.VoxelShellBuilder;
import com.sk89q.worldedit.forge.preview.client.ClientPreviewManager;
import com.sk89q.worldedit.forge.preview.client.ClientSelectionManager;
import com.sk89q.worldedit.session.PreviewSyncHandler;

/**
 * Compact left-side Shapes / Wand control panel unified under the {@code V} key alongside the Schematic Viewer.
 */
public class GuiShapeSelection extends GuiScreen {

    private static final int PANEL_WIDTH = 224;
    private static final int PANEL_HEIGHT = 274;

    private static final int BTN_TAB_SCHEMATIC = 1;
    private static final int BTN_TAB_SHAPES = 2;
    private static final int BTN_TAB_BRUSH = 3;
    private static final int BTN_TAB_CLIPBOARD = 4;

    private static final int BTN_MODE_CUBOID = 10;
    private static final int BTN_MODE_EXTEND = 11;
    private static final int BTN_MODE_SPHERE = 12;
    private static final int BTN_MODE_ELLIPSOID = 13;
    private static final int BTN_MODE_CYL = 14;
    private static final int BTN_MODE_POLY = 15;
    private static final int BTN_MODE_CONVEX = 16;

    private static final int BTN_STYLE = 20;
    private static final int BTN_FILL_MODE = 21;
    private static final int BTN_LIVE_CURSOR = 22;
    private static final int BTN_NATIVE_CUI = 23;

    private static final int BTN_PICK = 25;

    private static final int BTN_FILL = 30;
    private static final int BTN_HOLLOW = 31;
    private static final int BTN_CLEAR = 32;
    private static final int BTN_COPY_3D = 33;
    private static final int BTN_UNDO = 34;
    private static final int BTN_DESEL = 35;

    private int panelLeft;
    private int panelTop;

    private GuiTextField patternField;
    private String patternTextCache;
    private GuiButton styleBtn;
    private GuiButton fillModeBtn;
    private GuiButton liveBtn;
    private GuiButton cuiBtn;
    private GuiButton fillBtn;
    private GuiButton hollowBtn;
    private GuiButton clearBtn;
    private GuiButton copy3dBtn;
    private GuiButton deselBtn;
    private final GuiButton[] modeButtons = new GuiButton[7];

    @Override
    @SuppressWarnings("unchecked")
    public void initGui() {
        Keyboard.enableRepeatEvents(true);
        this.buttonList.clear();
        panelLeft = 6;
        panelTop = Math.max(4, (this.height - PANEL_HEIGHT) / 2);

        int x0 = panelLeft + 8;

        // Top tab bar: [Schem] | [Clip] | [Shapes] | [Brush]
        GuiButton tabSchem = new GuiButton(BTN_TAB_SCHEMATIC, x0, panelTop + 6, 49, 16, "Schem");
        GuiButton tabClip = new GuiButton(BTN_TAB_CLIPBOARD, x0 + 52, panelTop + 6, 47, 16, "Clip");
        GuiButton tabShapes = new GuiButton(BTN_TAB_SHAPES, x0 + 102, panelTop + 6, 54, 16, "\u00a7bShapes");
        tabShapes.enabled = false;
        GuiButton tabBrush = new GuiButton(BTN_TAB_BRUSH, x0 + 159, panelTop + 6, 49, 16, "Brush");
        this.buttonList.add(tabSchem);
        this.buttonList.add(tabClip);
        this.buttonList.add(tabShapes);
        this.buttonList.add(tabBrush);

        // 7 shape modes (2 compact rows)
        this.buttonList.add(modeButtons[0] = new GuiButton(BTN_MODE_CUBOID, x0, panelTop + 36, 50, 18, "Cuboid"));
        this.buttonList.add(modeButtons[1] = new GuiButton(BTN_MODE_EXTEND, x0 + 52, panelTop + 36, 50, 18, "Extend"));
        this.buttonList.add(modeButtons[2] = new GuiButton(BTN_MODE_SPHERE, x0 + 104, panelTop + 36, 50, 18, "Sphere"));
        this.buttonList
            .add(modeButtons[3] = new GuiButton(BTN_MODE_ELLIPSOID, x0 + 156, panelTop + 36, 52, 18, "Ellips."));

        this.buttonList.add(modeButtons[4] = new GuiButton(BTN_MODE_CYL, x0, panelTop + 56, 68, 18, "Cylinder"));
        this.buttonList.add(modeButtons[5] = new GuiButton(BTN_MODE_POLY, x0 + 70, panelTop + 56, 68, 18, "Poly 2D"));
        this.buttonList.add(modeButtons[6] = new GuiButton(BTN_MODE_CONVEX, x0 + 140, panelTop + 56, 68, 18, "Convex"));

        // Visual toggles (2x2)
        this.buttonList.add(styleBtn = new GuiButton(BTN_STYLE, x0, panelTop + 106, 102, 18, ""));
        this.buttonList.add(fillModeBtn = new GuiButton(BTN_FILL_MODE, x0 + 106, panelTop + 106, 102, 18, ""));
        this.buttonList.add(liveBtn = new GuiButton(BTN_LIVE_CURSOR, x0, panelTop + 126, 102, 18, ""));
        this.buttonList.add(cuiBtn = new GuiButton(BTN_NATIVE_CUI, x0 + 106, panelTop + 126, 102, 18, ""));

        // Pattern input field + GTNH Block Picker button (empty = block in hand)
        String prevPattern = patternTextCache != null ? patternTextCache
            : (patternField != null ? patternField.getText()
                : ClientSelectionManager.getInstance()
                    .getLastPattern());
        patternField = new GuiTextField(this.fontRendererObj, x0, panelTop + 162, 166, 17);
        patternField.setMaxStringLength(128);
        patternField.setText(prevPattern);
        patternField.setFocused(false);
        this.buttonList.add(new GuiButton(BTN_PICK, x0 + 170, panelTop + 161, 38, 19, "Pick"));

        // Quick actions (2x3)
        this.buttonList.add(fillBtn = new GuiButton(BTN_FILL, x0, panelTop + 214, 66, 20, "\u00a7aFill"));
        this.buttonList.add(hollowBtn = new GuiButton(BTN_HOLLOW, x0 + 70, panelTop + 214, 66, 20, "\u00a7bHollow"));
        this.buttonList.add(clearBtn = new GuiButton(BTN_CLEAR, x0 + 140, panelTop + 214, 68, 20, "\u00a7eClear"));

        this.buttonList.add(copy3dBtn = new GuiButton(BTN_COPY_3D, x0, panelTop + 237, 66, 20, "Copy -> 3D"));
        this.buttonList.add(new GuiButton(BTN_UNDO, x0 + 70, panelTop + 237, 66, 20, "Undo"));
        this.buttonList.add(deselBtn = new GuiButton(BTN_DESEL, x0 + 140, panelTop + 237, 68, 20, "\u00a7cDesel"));

        ClientSelectionManager.getInstance()
            .requestSync();
        syncLabels();
    }

    @Override
    public void onGuiClosed() {
        Keyboard.enableRepeatEvents(false);
        if (patternField != null) {
            patternTextCache = patternField.getText();
            ClientSelectionManager.getInstance()
                .setLastPattern(patternTextCache);
        }
    }

    @Override
    public void updateScreen() {
        if (patternField != null) {
            patternField.updateCursorCounter();
        }
        syncLabels();
    }

    private void syncLabels() {
        ClientSelectionManager mgr = ClientSelectionManager.getInstance();
        SelectionSnapshot snap = mgr.getServerSnapshot();
        byte activeMode = snap != null ? snap.getMode() : SelectionSnapshot.MODE_CUBOID;
        boolean hasSelection = snap != null && snap.isDefined();
        boolean hasAny = snap != null && (snap.hasPrimary() || snap.isDefined());

        String[] names = { "Cuboid", "Extend", "Sphere", "Ellips.", "Cylinder", "Poly 2D", "Convex" };
        for (int i = 0; i < modeButtons.length; i++) {
            boolean active = (activeMode == i);
            modeButtons[i].displayString = active ? ("\u00a7a" + names[i]) : names[i];
        }

        switch (mgr.getVisualStyle()) {
            case BOTH:
                styleBtn.displayString = "Style: Grid+Tint";
                break;
            case GRID:
                styleBtn.displayString = "Style: Grid";
                break;
            case TINT:
                styleBtn.displayString = "Style: Tint";
                break;
        }
        fillModeBtn.displayString = mgr.getFillMode() == ClientSelectionManager.FillMode.HOLLOW ? "Hint: \u00a7bHollow"
            : "Hint: \u00a7aFilled";
        liveBtn.displayString = mgr.isLiveCursorEnabled() ? "Live: \u00a7aON" : "Live: \u00a7cOFF";
        cuiBtn.displayString = mgr.isNativeCuiEnabled() ? "CUI: \u00a7aON" : "CUI: \u00a7cOFF";

        fillBtn.enabled = hasSelection;
        hollowBtn.enabled = hasSelection;
        clearBtn.enabled = hasSelection;
        copy3dBtn.enabled = hasSelection;
        deselBtn.enabled = hasAny;
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        ClientSelectionManager mgr = ClientSelectionManager.getInstance();
        ClientPreviewManager previewMgr = ClientPreviewManager.getInstance();
        String pattern = patternField != null ? patternField.getText() : "";

        switch (button.id) {
            case BTN_TAB_SCHEMATIC:
                if (previewMgr.hasActivePreview() || previewMgr.isLoading()) {
                    previewMgr.openGui(PreviewSyncHandler.GUI_CONTROL);
                } else {
                    previewMgr.openGui(PreviewSyncHandler.GUI_BROWSER);
                }
                return;
            case BTN_TAB_CLIPBOARD:
                previewMgr.openGui(PreviewSyncHandler.GUI_CLIPBOARD);
                return;
            case BTN_TAB_BRUSH:
                previewMgr.openGui(PreviewSyncHandler.GUI_BRUSH);
                return;
            case BTN_PICK:
                patternTextCache = pattern;
                this.mc.displayGuiScreen(new GuiBlockPicker(this, "Pick Shape Block (GTNH)", true, true, (tok, mix) -> {
                    String current = patternTextCache != null ? patternTextCache.trim() : "";
                    if (mix && !current.isEmpty()) {
                        patternTextCache = current + "," + tok;
                    } else {
                        patternTextCache = tok;
                    }
                    mgr.setLastPattern(patternTextCache);
                }));
                return;
            case BTN_MODE_CUBOID:
                mgr.setMode(SelectionSnapshot.MODE_CUBOID);
                break;
            case BTN_MODE_EXTEND:
                mgr.setMode(SelectionSnapshot.MODE_EXTEND);
                break;
            case BTN_MODE_SPHERE:
                mgr.setMode(SelectionSnapshot.MODE_SPHERE);
                break;
            case BTN_MODE_ELLIPSOID:
                mgr.setMode(SelectionSnapshot.MODE_ELLIPSOID);
                break;
            case BTN_MODE_CYL:
                mgr.setMode(SelectionSnapshot.MODE_CYLINDER);
                break;
            case BTN_MODE_POLY:
                mgr.setMode(SelectionSnapshot.MODE_POLY);
                break;
            case BTN_MODE_CONVEX:
                mgr.setMode(SelectionSnapshot.MODE_CONVEX);
                break;
            case BTN_STYLE:
                mgr.cycleVisualStyle();
                break;
            case BTN_FILL_MODE:
                mgr.toggleFillMode();
                break;
            case BTN_LIVE_CURSOR:
                mgr.toggleLiveCursor();
                break;
            case BTN_NATIVE_CUI:
                mgr.toggleNativeCui();
                break;
            case BTN_FILL:
                mgr.fill(pattern);
                break;
            case BTN_HOLLOW:
                mgr.hollow(pattern);
                break;
            case BTN_CLEAR:
                mgr.clearToAir();
                break;
            case BTN_COPY_3D:
                mgr.copyToPreview3D();
                previewMgr.openGui(PreviewSyncHandler.GUI_CONTROL);
                return;
            case BTN_UNDO:
                mgr.undo();
                break;
            case BTN_DESEL:
                mgr.deselect();
                break;
            default:
                break;
        }
        syncLabels();
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) {
        super.mouseClicked(mouseX, mouseY, mouseButton);
        if (patternField != null) {
            patternField.mouseClicked(mouseX, mouseY, mouseButton);
        }
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) {
        if (keyCode == Keyboard.KEY_ESCAPE) {
            this.mc.displayGuiScreen(null);
            return;
        }
        if (patternField != null && patternField.isFocused()) {
            patternField.textboxKeyTyped(typedChar, keyCode);
            patternTextCache = patternField.getText();
            ClientSelectionManager.getInstance()
                .setLastPattern(patternTextCache);
            return;
        }
        super.keyTyped(typedChar, keyCode);
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        ClientSelectionManager mgr = ClientSelectionManager.getInstance();
        SelectionSnapshot snap = mgr.getServerSnapshot();

        drawRect(panelLeft, panelTop, panelLeft + PANEL_WIDTH, panelTop + PANEL_HEIGHT, 0xCC12161E);
        drawHorizontalLine(panelLeft, panelLeft + PANEL_WIDTH - 1, panelTop, 0xFF3A8FB7);
        drawHorizontalLine(panelLeft, panelLeft + PANEL_WIDTH - 1, panelTop + PANEL_HEIGHT - 1, 0xFF3A8FB7);
        drawVerticalLine(panelLeft, panelTop, panelTop + PANEL_HEIGHT - 1, 0xFF3A8FB7);
        drawVerticalLine(panelLeft + PANEL_WIDTH - 1, panelTop, panelTop + PANEL_HEIGHT - 1, 0xFF3A8FB7);

        int x0 = panelLeft + 8;
        this.fontRendererObj.drawStringWithShadow("Wand Shape Mode", x0, panelTop + 25, 0x7FE3FF);

        // Live selection readout box
        drawRect(x0, panelTop + 78, panelLeft + PANEL_WIDTH - 8, panelTop + 102, 0x66000000);
        if (snap == null || (!snap.hasPrimary() && !snap.isDefined())) {
            this.fontRendererObj.drawStringWithShadow("Left-click with wand to start", x0 + 4, panelTop + 81, 0xAAAAAA);
            String ext = mgr.isExternalCuiPresent() ? "External WECUI detected" : "Blocky voxel CUI active";
            this.fontRendererObj.drawStringWithShadow(ext, x0 + 4, panelTop + 91, 0x7799AA);
        } else {
            String dimsLine = snap.getModeName() + " | " + snap.getDimensionSummary();
            this.fontRendererObj.drawStringWithShadow(
                this.fontRendererObj.trimStringToWidth(dimsLine, PANEL_WIDTH - 24),
                x0 + 4,
                panelTop + 81,
                0xFFFFFF);
            String counts;
            if (snap.isDefined()) {
                int shellEst = VoxelShellBuilder.build(snap, 32768).estimatedShellBlocks;
                counts = "Fill: " + formatCount(snap.getArea()) + " | Shell: " + formatCount(shellEst);
            } else {
                counts = "Aim & right-click to finish";
            }
            this.fontRendererObj.drawStringWithShadow(
                this.fontRendererObj.trimStringToWidth(counts, PANEL_WIDTH - 24),
                x0 + 4,
                panelTop + 91,
                0x88E5CC);
        }

        this.fontRendererObj.drawStringWithShadow("Block / Pattern (blank = hand):", x0, panelTop + 150, 0xBBBBBB);
        if (patternField != null) {
            patternField.drawTextBox();
        }

        drawBlockPreviewBar(x0, panelTop + 183, PANEL_WIDTH - 16);

        drawCenteredString(
            this.fontRendererObj,
            "Block-aligned voxel preview  |  Esc close",
            panelLeft + PANEL_WIDTH / 2,
            panelTop + 262,
            0x999999);

        super.drawScreen(mouseX, mouseY, partialTicks);
    }

    private void drawBlockPreviewBar(int x, int y, int width) {
        drawRect(x, y, x + width, y + 24, 0x880B0F16);
        String raw = patternField != null ? patternField.getText()
            .trim() : "";
        if (raw.isEmpty()) {
            ItemStack held = this.mc != null && this.mc.thePlayer != null ? this.mc.thePlayer.getCurrentEquippedItem()
                : null;
            if (held != null && held.getItem() instanceof ItemBlock) {
                Block b = Block.getBlockFromItem(held.getItem());
                int id = b != null ? Block.getIdFromBlock(b) : 0;
                int meta = Math.max(0, held.getItemDamage());
                ItemStack icon = new ItemStack(held.getItem(), 1, meta);
                ClientBlockCatalog.drawBlockIcon(this.mc, icon, x + 4, y + 4);
                String name = b != null
                    ? ClientBlockCatalog
                        .safeDisplayName(b, icon, String.valueOf(Block.blockRegistry.getNameForObject(b)))
                    : "Block";
                this.fontRendererObj.drawStringWithShadow(
                    this.fontRendererObj.trimStringToWidth("Hand: " + name, width - 26),
                    x + 24,
                    y + 3,
                    0x88E5CC);
                this.fontRendererObj
                    .drawStringWithShadow("ID " + ClientBlockCatalog.formatIdMeta(id, meta), x + 24, y + 13, 0x99AABB);
            } else {
                this.fontRendererObj.drawStringWithShadow("Blank = block in hand (none held)", x + 6, y + 8, 0xAAAAAA);
            }
            return;
        }

        List<ResolvedToken> tokens = ClientBlockCatalog.resolveTokens(raw, this.mc);
        if (tokens.isEmpty()) {
            return;
        }
        if (tokens.size() == 1) {
            ResolvedToken tok = tokens.get(0);
            if (tok.stack != null) {
                ClientBlockCatalog.drawBlockIcon(this.mc, tok.stack, x + 4, y + 4);
            }
            int tx = tok.stack != null ? x + 24 : x + 6;
            int color = tok.valid ? 0xFFFFFF : 0xFF6666;
            this.fontRendererObj.drawStringWithShadow(
                this.fontRendererObj.trimStringToWidth(tok.percentPrefix + tok.displayName, width - (tx - x) - 4),
                tx,
                y + 3,
                color);
            String sub = tok.valid
                ? (tok.blockId >= 0 ? ("ID " + ClientBlockCatalog.formatIdMeta(tok.blockId, tok.meta)) : "Special")
                : "Not found - click Pick to browse";
            this.fontRendererObj.drawStringWithShadow(sub, tx, y + 13, tok.valid ? 0x99CCFF : 0xFF9966);
        } else {
            int ix = x + 4;
            int shown = Math.min(4, tokens.size());
            boolean anyInvalid = false;
            for (int i = 0; i < shown; i++) {
                ResolvedToken tok = tokens.get(i);
                if (!tok.valid) {
                    anyInvalid = true;
                }
                if (tok.stack != null) {
                    ClientBlockCatalog.drawBlockIcon(this.mc, tok.stack, ix, y + 4);
                    ix += 18;
                }
            }
            String label = tokens.size() + " block mix" + (anyInvalid ? " \u00a7c(!)" : "");
            this.fontRendererObj.drawStringWithShadow(label, Math.max(ix + 4, x + 24), y + 8, 0xFFE388);
        }
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }

    private static String formatCount(int blocks) {
        if (blocks >= 1000000) {
            return String.format("%.1fM", blocks / 1000000.0D);
        }
        if (blocks >= 1000) {
            return String.format("%.1fk", blocks / 1000.0D);
        }
        return String.valueOf(blocks);
    }
}
