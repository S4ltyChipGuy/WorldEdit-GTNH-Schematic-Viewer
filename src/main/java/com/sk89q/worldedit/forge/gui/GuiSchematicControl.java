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

import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;

import org.lwjgl.input.Keyboard;

import com.sk89q.worldedit.forge.preview.PreviewSnapshot;
import com.sk89q.worldedit.forge.preview.client.ClientClipboardManager;
import com.sk89q.worldedit.forge.preview.client.ClientPreviewManager;
import com.sk89q.worldedit.session.PreviewSyncHandler;

/**
 * Compact left-side control panel for moving, rotating, flipping, slicing, saving, and building the active schematic
 * preview while keeping the 3D hologram unobstructed in the world.
 */
public class GuiSchematicControl extends GuiScreen {

    private static final int PANEL_WIDTH = 222;
    private static final int PANEL_HEIGHT = 252;
    private static final int TAB_OFFSET = 22;

    private static final int BTN_X_M10 = 1;
    private static final int BTN_X_M1 = 2;
    private static final int BTN_X_P1 = 3;
    private static final int BTN_X_P10 = 4;
    private static final int BTN_Y_M10 = 5;
    private static final int BTN_Y_M1 = 6;
    private static final int BTN_Y_P1 = 7;
    private static final int BTN_Y_P10 = 8;
    private static final int BTN_Z_M10 = 9;
    private static final int BTN_Z_M1 = 10;
    private static final int BTN_Z_P1 = 11;
    private static final int BTN_Z_P10 = 12;

    private static final int BTN_MOVE_HERE = 13;
    private static final int BTN_RESET_TRANSFORM = 14;
    private static final int BTN_ROT_CCW = 15;
    private static final int BTN_ROT_CW = 16;
    private static final int BTN_FLIP_EW = 17;
    private static final int BTN_FLIP_NS = 18;
    private static final int BTN_LAYER_MODE = 19;
    private static final int BTN_LAYER_DEC = 20;
    private static final int BTN_LAYER_INC = 21;
    private static final int BTN_OPACITY = 22;
    private static final int BTN_RENDER_MODE = 23;
    private static final int BTN_VISIBLE = 24;
    private static final int BTN_BUILD = 25;
    private static final int BTN_IGNORE_AIR = 26;
    private static final int BTN_SELECT_PASTED = 27;
    private static final int BTN_LOAD = 28;
    private static final int BTN_CLEAR = 29;
    private static final int BTN_TAB_SCHEMATIC = 30;
    private static final int BTN_TAB_CLIPBOARD = 31;
    private static final int BTN_TAB_SHAPES = 32;
    private static final int BTN_TAB_BRUSH = 33;
    private static final int BTN_SAVE = 34;
    private static final int BTN_SAVE_CONFIRM = 35;
    private static final int BTN_SAVE_CANCEL = 36;

    private int panelLeft;
    private int panelTop;

    private GuiButton layerModeBtn;
    private GuiButton layerDecBtn;
    private GuiButton layerIncBtn;
    private GuiButton opacityBtn;
    private GuiButton renderModeBtn;
    private GuiButton visibleBtn;
    private GuiButton buildBtn;
    private GuiButton ignoreAirBtn;
    private GuiButton selectPastedBtn;
    private GuiButton saveBtn;
    private GuiButton loadBtn;
    private GuiButton clearBtn;
    private GuiTextField saveField;
    private GuiButton saveConfirmBtn;
    private GuiButton saveCancelBtn;
    private boolean saveMode = false;
    private String armedOverwriteTarget = null;

    @Override
    @SuppressWarnings("unchecked")
    public void initGui() {
        Keyboard.enableRepeatEvents(true);
        this.buttonList.clear();
        saveMode = false;
        armedOverwriteTarget = null;
        panelLeft = 6;
        panelTop = Math.max(4, (this.height - PANEL_HEIGHT) / 2);

        int x0 = panelLeft + 8;
        int yBase = panelTop + TAB_OFFSET;

        // Top 4-tab bar: [Schem] | [Clip] | [Shapes] | [Brush]
        GuiButton tabSchem = new GuiButton(BTN_TAB_SCHEMATIC, x0, panelTop + 5, 49, 16, "\u00a7bSchem");
        tabSchem.enabled = false;
        this.buttonList.add(tabSchem);
        this.buttonList.add(new GuiButton(BTN_TAB_CLIPBOARD, x0 + 52, panelTop + 5, 46, 16, "Clip"));
        this.buttonList.add(new GuiButton(BTN_TAB_SHAPES, x0 + 101, panelTop + 5, 52, 16, "Shapes"));
        this.buttonList.add(new GuiButton(BTN_TAB_BRUSH, x0 + 156, panelTop + 5, 50, 16, "Brush"));

        addAxisRow(x0, yBase + 30, BTN_X_M10, BTN_X_M1, BTN_X_P1, BTN_X_P10);
        addAxisRow(x0, yBase + 48, BTN_Y_M10, BTN_Y_M1, BTN_Y_P1, BTN_Y_P10);
        addAxisRow(x0, yBase + 66, BTN_Z_M10, BTN_Z_M1, BTN_Z_P1, BTN_Z_P10);

        this.buttonList.add(new GuiButton(BTN_MOVE_HERE, x0, yBase + 88, 101, 18, "Move Here"));
        this.buttonList.add(new GuiButton(BTN_RESET_TRANSFORM, x0 + 105, yBase + 88, 101, 18, "Reset Rot"));

        this.buttonList.add(new GuiButton(BTN_ROT_CCW, x0, yBase + 109, 101, 18, "Rot -90\u00b0"));
        this.buttonList.add(new GuiButton(BTN_ROT_CW, x0 + 105, yBase + 109, 101, 18, "Rot +90\u00b0"));

        this.buttonList.add(new GuiButton(BTN_FLIP_EW, x0, yBase + 130, 101, 18, "Flip E/W"));
        this.buttonList.add(new GuiButton(BTN_FLIP_NS, x0 + 105, yBase + 130, 101, 18, "Flip N/S"));

        this.buttonList.add(layerModeBtn = new GuiButton(BTN_LAYER_MODE, x0, yBase + 151, 118, 18, ""));
        this.buttonList.add(layerDecBtn = new GuiButton(BTN_LAYER_DEC, x0 + 122, yBase + 151, 20, 18, "-"));
        this.buttonList.add(layerIncBtn = new GuiButton(BTN_LAYER_INC, x0 + 186, yBase + 151, 20, 18, "+"));

        this.buttonList.add(opacityBtn = new GuiButton(BTN_OPACITY, x0, yBase + 172, 78, 18, ""));
        this.buttonList.add(renderModeBtn = new GuiButton(BTN_RENDER_MODE, x0 + 81, yBase + 172, 70, 18, ""));
        this.buttonList.add(visibleBtn = new GuiButton(BTN_VISIBLE, x0 + 154, yBase + 172, 52, 18, ""));

        this.buttonList.add(buildBtn = new GuiButton(BTN_BUILD, x0, yBase + 193, 52, 20, "\u00a7aBUILD"));
        this.buttonList.add(ignoreAirBtn = new GuiButton(BTN_IGNORE_AIR, x0 + 55, yBase + 193, 24, 20, ""));
        this.buttonList.add(selectPastedBtn = new GuiButton(BTN_SELECT_PASTED, x0 + 82, yBase + 193, 24, 20, ""));
        this.buttonList.add(saveBtn = new GuiButton(BTN_SAVE, x0 + 109, yBase + 193, 36, 20, "\u00a76Save"));
        this.buttonList.add(loadBtn = new GuiButton(BTN_LOAD, x0 + 148, yBase + 193, 34, 20, "Load"));
        this.buttonList.add(clearBtn = new GuiButton(BTN_CLEAR, x0 + 185, yBase + 193, 21, 20, "\u00a7cX"));

        String prevSave = saveField != null ? saveField.getText() : "";
        saveField = new GuiTextField(this.fontRendererObj, x0, yBase + 195, 102, 16);
        saveField.setMaxStringLength(64);
        saveField.setText(prevSave);
        saveField.setVisible(saveMode);
        this.buttonList.add(saveConfirmBtn = new GuiButton(BTN_SAVE_CONFIRM, x0 + 105, yBase + 193, 62, 20, "Save"));
        this.buttonList.add(saveCancelBtn = new GuiButton(BTN_SAVE_CANCEL, x0 + 170, yBase + 193, 36, 20, "Back"));

        ClientPreviewManager.getInstance()
            .requestSchematicList();
        syncLabels();
    }

    @Override
    public void onGuiClosed() {
        Keyboard.enableRepeatEvents(false);
    }

    @SuppressWarnings("unchecked")
    private void addAxisRow(int x0, int y, int idM10, int idM1, int idP1, int idP10) {
        this.buttonList.add(new GuiButton(idM10, x0, y, 26, 16, "-10"));
        this.buttonList.add(new GuiButton(idM1, x0 + 28, y, 22, 16, "-1"));
        this.buttonList.add(new GuiButton(idP1, x0 + 156, y, 22, 16, "+1"));
        this.buttonList.add(new GuiButton(idP10, x0 + 180, y, 26, 16, "+10"));
    }

    @Override
    public void updateScreen() {
        ClientPreviewManager manager = ClientPreviewManager.getInstance();
        if (!manager.hasActivePreview() && !manager.isLoading()) {
            this.mc.displayGuiScreen(null);
            return;
        }
        if (saveField != null) saveField.updateCursorCounter();
        syncLabels();
    }

    @SuppressWarnings("unchecked")
    private void syncLabels() {
        ClientPreviewManager manager = ClientPreviewManager.getInstance();
        PreviewSnapshot snap = manager.getActiveSnapshot();
        boolean ready = snap != null;

        for (Object obj : this.buttonList) {
            if (obj instanceof GuiButton) {
                GuiButton btn = (GuiButton) obj;
                if (btn.id == BTN_TAB_SCHEMATIC) {
                    btn.enabled = false;
                } else if (btn.id == BTN_TAB_CLIPBOARD || btn.id == BTN_TAB_SHAPES
                    || btn.id == BTN_TAB_BRUSH
                    || btn.id == BTN_LOAD
                    || btn.id == BTN_CLEAR) {
                        btn.enabled = true;
                    } else if (btn.id != BTN_SAVE_CONFIRM && btn.id != BTN_SAVE_CANCEL) {
                        btn.enabled = ready;
                    }
            }
        }

        switch (manager.getLayerMode()) {
            case ALL:
                layerModeBtn.displayString = "Layer: All";
                break;
            case SINGLE:
                layerModeBtn.displayString = "Layer: Single";
                break;
            case BELOW_AND_CURRENT:
                layerModeBtn.displayString = "Layer: <= Y";
                break;
        }

        boolean slicing = ready && manager.getLayerMode() != ClientPreviewManager.LayerMode.ALL;
        layerDecBtn.enabled = slicing;
        layerIncBtn.enabled = slicing;

        opacityBtn.displayString = "Alpha: " + manager.getOpacityPercent() + "%";
        boolean blocksIncluded = ready && snap.isBlocksIncluded();
        renderModeBtn.enabled = blocksIncluded;
        renderModeBtn.displayString = !ready ? "Blocks"
            : (blocksIncluded ? (manager.getRenderMode() == ClientPreviewManager.RenderMode.BLOCKS ? "Blocks" : "Wire")
                : "WireOnly");
        visibleBtn.displayString = manager.isVisible() ? "Hide" : "Show";

        ignoreAirBtn.displayString = manager.isIgnoreAir() ? "\u00a7a-a" : "\u00a77-a";
        selectPastedBtn.displayString = manager.isSelectPasted() ? "\u00a7a-s" : "\u00a77-s";

        buildBtn.visible = !saveMode;
        ignoreAirBtn.visible = !saveMode;
        selectPastedBtn.visible = !saveMode;
        saveBtn.visible = !saveMode;
        loadBtn.visible = !saveMode;
        clearBtn.visible = !saveMode;
        saveBtn.enabled = ready && ClientClipboardManager.getInstance()
            .canSaveSchematics();

        saveConfirmBtn.visible = saveMode;
        saveCancelBtn.visible = saveMode;
        if (saveField != null) {
            saveField.setVisible(saveMode);
        }
        if (saveMode) {
            String txt = saveField != null ? saveField.getText()
                .trim() : "";
            boolean exists = !txt.isEmpty() && ClientClipboardManager.getInstance()
                .schematicExists(txt);
            saveConfirmBtn.displayString = exists ? "\u00a7cOverwrite!" : "\u00a7aSave";
            saveConfirmBtn.enabled = !txt.isEmpty();
        }
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        ClientPreviewManager manager = ClientPreviewManager.getInstance();
        int mult = isShiftKeyDown() ? 10 : 1;

        switch (button.id) {
            case BTN_X_M10:
                manager.moveDelta(-10 * mult, 0, 0);
                break;
            case BTN_X_M1:
                manager.moveDelta(-mult, 0, 0);
                break;
            case BTN_X_P1:
                manager.moveDelta(mult, 0, 0);
                break;
            case BTN_X_P10:
                manager.moveDelta(10 * mult, 0, 0);
                break;
            case BTN_Y_M10:
                manager.moveDelta(0, -10 * mult, 0);
                break;
            case BTN_Y_M1:
                manager.moveDelta(0, -mult, 0);
                break;
            case BTN_Y_P1:
                manager.moveDelta(0, mult, 0);
                break;
            case BTN_Y_P10:
                manager.moveDelta(0, 10 * mult, 0);
                break;
            case BTN_Z_M10:
                manager.moveDelta(0, 0, -10 * mult);
                break;
            case BTN_Z_M1:
                manager.moveDelta(0, 0, -mult);
                break;
            case BTN_Z_P1:
                manager.moveDelta(0, 0, mult);
                break;
            case BTN_Z_P10:
                manager.moveDelta(0, 0, 10 * mult);
                break;
            case BTN_MOVE_HERE:
                manager.moveHere();
                break;
            case BTN_RESET_TRANSFORM:
                manager.resetTransform();
                break;
            case BTN_ROT_CCW:
                manager.rotateY(-90);
                break;
            case BTN_ROT_CW:
                manager.rotateY(90);
                break;
            case BTN_FLIP_EW:
                manager.flip(0);
                break;
            case BTN_FLIP_NS:
                manager.flip(1);
                break;
            case BTN_LAYER_MODE:
                manager.cycleLayerMode();
                break;
            case BTN_LAYER_DEC:
                manager.stepLayerY(-mult);
                break;
            case BTN_LAYER_INC:
                manager.stepLayerY(mult);
                break;
            case BTN_OPACITY:
                manager.cycleOpacity();
                break;
            case BTN_RENDER_MODE:
                manager.toggleRenderMode();
                break;
            case BTN_VISIBLE:
                manager.toggleVisibility();
                break;
            case BTN_IGNORE_AIR:
                manager.toggleIgnoreAir();
                break;
            case BTN_SELECT_PASTED:
                manager.toggleSelectPasted();
                break;
            case BTN_BUILD:
                manager.build();
                this.mc.displayGuiScreen(null);
                return;
            case BTN_LOAD:
                manager.openGui(PreviewSyncHandler.GUI_BROWSER);
                return;
            case BTN_CLEAR:
                manager.clearPreview();
                this.mc.displayGuiScreen(null);
                return;
            case BTN_TAB_CLIPBOARD:
                manager.openGui(PreviewSyncHandler.GUI_CLIPBOARD);
                return;
            case BTN_TAB_SHAPES:
                manager.openGui(PreviewSyncHandler.GUI_SHAPES);
                return;
            case BTN_TAB_BRUSH:
                manager.openGui(PreviewSyncHandler.GUI_BRUSH);
                return;
            case BTN_SAVE: {
                PreviewSnapshot active = manager.getActiveSnapshot();
                if (active != null && saveField != null) {
                    saveMode = true;
                    armedOverwriteTarget = null;
                    saveField.setText(ClientClipboardManager.sanitizeSuggestedName(active.getName()));
                    saveField.setFocused(true);
                }
                break;
            }
            case BTN_SAVE_CONFIRM:
                submitSave(false);
                break;
            case BTN_SAVE_CANCEL:
                saveMode = false;
                armedOverwriteTarget = null;
                if (saveField != null) saveField.setFocused(false);
                break;
            default:
                break;
        }
        syncLabels();
    }

    private void submitSave(boolean fromEnter) {
        if (saveField == null) {
            saveMode = false;
            armedOverwriteTarget = null;
            return;
        }
        String name = saveField.getText()
            .trim();
        if (name.isEmpty()) {
            return;
        }
        ClientClipboardManager clipMgr = ClientClipboardManager.getInstance();
        boolean overwrite = clipMgr.schematicExists(name);
        if (overwrite && fromEnter) {
            String norm = ClientClipboardManager.normalizeSchemName(name);
            if (!norm.equals(armedOverwriteTarget)) {
                armedOverwriteTarget = norm;
                return;
            }
        }
        clipMgr.saveSchematic(-1, name, overwrite);
        saveMode = false;
        armedOverwriteTarget = null;
        saveField.setFocused(false);
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) {
        super.mouseClicked(mouseX, mouseY, mouseButton);
        if (saveMode && saveField != null) {
            saveField.mouseClicked(mouseX, mouseY, mouseButton);
        }
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) {
        if (saveMode && saveField != null) {
            if (keyCode == Keyboard.KEY_ESCAPE) {
                saveMode = false;
                armedOverwriteTarget = null;
                saveField.setFocused(false);
                syncLabels();
                return;
            }
            if (keyCode == Keyboard.KEY_RETURN || keyCode == Keyboard.KEY_NUMPADENTER) {
                submitSave(true);
                syncLabels();
                return;
            }
            String before = saveField.getText();
            saveField.textboxKeyTyped(typedChar, keyCode);
            if (!before.equals(saveField.getText())) {
                armedOverwriteTarget = null;
            }
            syncLabels();
            return;
        }
        if (keyCode == Keyboard.KEY_ESCAPE) {
            this.mc.displayGuiScreen(null);
            return;
        }
        super.keyTyped(typedChar, keyCode);
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        ClientPreviewManager manager = ClientPreviewManager.getInstance();
        PreviewSnapshot snap = manager.getActiveSnapshot();
        if (snap == null && !manager.isLoading()) {
            this.mc.displayGuiScreen(null);
            return;
        }

        drawRect(panelLeft, panelTop, panelLeft + PANEL_WIDTH, panelTop + PANEL_HEIGHT, 0xCC12161E);
        drawHorizontalLine(panelLeft, panelLeft + PANEL_WIDTH - 1, panelTop, 0xFF3A8FB7);
        drawHorizontalLine(panelLeft, panelLeft + PANEL_WIDTH - 1, panelTop + PANEL_HEIGHT - 1, 0xFF3A8FB7);
        drawVerticalLine(panelLeft, panelTop, panelTop + PANEL_HEIGHT - 1, 0xFF3A8FB7);
        drawVerticalLine(panelLeft + PANEL_WIDTH - 1, panelTop, panelTop + PANEL_HEIGHT - 1, 0xFF3A8FB7);

        int yBase = panelTop + TAB_OFFSET;
        int centerX = panelLeft + PANEL_WIDTH / 2;
        if (snap == null) {
            this.fontRendererObj.drawStringWithShadow("Loading preview...", panelLeft + 8, yBase + 6, 0x7FE3FF);
            this.fontRendererObj.drawStringWithShadow(
                this.fontRendererObj.trimStringToWidth(manager.getLoadingStatusText(), PANEL_WIDTH - 16),
                panelLeft + 8,
                yBase + 17,
                0xFFD479);
            drawCenteredString(this.fontRendererObj, "X: --", centerX, yBase + 34, 0x888888);
            drawCenteredString(this.fontRendererObj, "Y: --", centerX, yBase + 52, 0x888888);
            drawCenteredString(this.fontRendererObj, "Z: --", centerX, yBase + 70, 0x888888);
            drawCenteredString(this.fontRendererObj, "--", panelLeft + 8 + 164, yBase + 156, 0x888888);
        } else {
            String title = this.fontRendererObj.trimStringToWidth(snap.getName(), PANEL_WIDTH - 16);
            this.fontRendererObj.drawStringWithShadow(title, panelLeft + 8, yBase + 6, 0x7FE3FF);

            String dims;
            if (manager.isLoading()) {
                dims = "\u00a7e" + manager.getLoadingStatusText();
            } else {
                dims = snap.getSizeX() + "x"
                    + snap.getSizeY()
                    + "x"
                    + snap.getSizeZ()
                    + " | "
                    + snap.getTransformSummary()
                    + (snap.isBlocksIncluded() ? " | " + formatCount(snap.getNonAirBlockCount()) : " | Wireframe");
            }
            this.fontRendererObj.drawStringWithShadow(
                this.fontRendererObj.trimStringToWidth(dims, PANEL_WIDTH - 16),
                panelLeft + 8,
                yBase + 17,
                0xBBBBBB);

            drawCenteredString(this.fontRendererObj, "X: " + snap.getWorldMinX(), centerX, yBase + 34, 0xFFFFFF);
            drawCenteredString(this.fontRendererObj, "Y: " + snap.getWorldMinY(), centerX, yBase + 52, 0xFFFFFF);
            drawCenteredString(this.fontRendererObj, "Z: " + snap.getWorldMinZ(), centerX, yBase + 70, 0xFFFFFF);

            String layerText = manager.getLayerMode() == ClientPreviewManager.LayerMode.ALL ? "All"
                : String.valueOf(manager.getLayerY());
            drawCenteredString(this.fontRendererObj, layerText, panelLeft + 8 + 164, yBase + 156, 0xDDDDDD);
        }

        if (saveMode && saveField != null) {
            saveField.drawTextBox();
        }

        String footer;
        if (saveMode) {
            String txt = saveField != null ? saveField.getText()
                .trim() : "";
            boolean exists = !txt.isEmpty() && ClientClipboardManager.getInstance()
                .schematicExists(txt);
            footer = exists ? "\u00a7cFile exists! Click Overwrite! or Enter again"
                : "\u00a7eSave raw copy (.schematic) \u2014 Enter / Esc";
        } else {
            footer = isShiftKeyDown() ? "\u00a7eShift active: x10 step  |  Save = raw copy"
                : "Shift: x10 step  |  Save = raw copy";
        }
        drawCenteredString(
            this.fontRendererObj,
            this.fontRendererObj.trimStringToWidth(footer, PANEL_WIDTH - 12),
            panelLeft + PANEL_WIDTH / 2,
            yBase + 218,
            0x999999);

        super.drawScreen(mouseX, mouseY, partialTicks);
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }

    private static String formatCount(int blocks) {
        if (blocks >= 1000000) {
            return String.format("%.1fM blks", blocks / 1000000.0D);
        }
        if (blocks >= 1000) {
            return String.format("%.1fk blks", blocks / 1000.0D);
        }
        return blocks + " blks";
    }
}
