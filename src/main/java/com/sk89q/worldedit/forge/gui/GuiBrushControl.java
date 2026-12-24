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
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import org.lwjgl.input.Keyboard;

import com.sk89q.worldedit.forge.WorldEditConfig;
import com.sk89q.worldedit.forge.preview.BrushSnapshot;
import com.sk89q.worldedit.forge.preview.client.ClientBrushManager;
import com.sk89q.worldedit.forge.preview.client.ClientPreviewManager;
import com.sk89q.worldedit.forge.preview.client.ClientSelectionManager;
import com.sk89q.worldedit.session.PreviewSyncHandler;

/**
 * Compact left-side Brush configurator & preview control panel unified under the {@code V} key alongside
 * Schematic and Shapes / Wand tabs.
 */
public class GuiBrushControl extends GuiScreen {

    private static final int PANEL_WIDTH = 222;
    private static final int PANEL_HEIGHT = 262;

    private static final int BTN_TAB_SCHEMATIC = 1;
    private static final int BTN_TAB_SHAPES = 2;
    private static final int BTN_TAB_BRUSH = 3;

    private static final int BTN_TYPE_SPHERE = 10;
    private static final int BTN_TYPE_CYL = 11;
    private static final int BTN_TYPE_CUBOID = 12;
    private static final int BTN_TYPE_SMOOTH = 13;
    private static final int BTN_TYPE_GRAVITY = 14;
    private static final int BTN_TYPE_CLIPBOARD = 15;

    private static final int BTN_HOLLOW = 20;
    private static final int BTN_RAD_M5 = 21;
    private static final int BTN_RAD_M1 = 22;
    private static final int BTN_RAD_P1 = 23;
    private static final int BTN_RAD_P5 = 24;

    private static final int BTN_HEIGHT_M5 = 30;
    private static final int BTN_HEIGHT_M1 = 31;
    private static final int BTN_HEIGHT_P1 = 32;
    private static final int BTN_HEIGHT_P5 = 33;

    private static final int BTN_STYLE = 40;
    private static final int BTN_PREVIEW_TOGGLE = 41;
    private static final int BTN_RANGE = 42;

    private static final int BTN_APPLY = 50;
    private static final int BTN_UNDO = 51;
    private static final int BTN_UNBIND = 52;

    private int panelLeft;
    private int panelTop;

    private byte selectedKind = BrushSnapshot.KIND_SPHERE;
    private boolean selectedHollow = false;
    private int selectedRadius = 3;
    private int selectedHeight = 3;
    private int selectedRange = 250;
    private boolean initializedFromHeld = false;

    private GuiTextField patternField;
    private GuiTextField maskField;
    private final GuiButton[] typeButtons = new GuiButton[6];
    private GuiButton hollowBtn;
    private GuiButton hM5Btn;
    private GuiButton hM1Btn;
    private GuiButton hP1Btn;
    private GuiButton hP5Btn;
    private GuiButton styleBtn;
    private GuiButton previewToggleBtn;
    private GuiButton rangeBtn;
    private GuiButton applyBtn;
    private GuiButton unbindBtn;

    @Override
    @SuppressWarnings("unchecked")
    public void initGui() {
        Keyboard.enableRepeatEvents(true);
        this.buttonList.clear();
        panelLeft = 6;
        panelTop = Math.max(4, (this.height - PANEL_HEIGHT) / 2);

        int x0 = panelLeft + 8;
        ClientBrushManager mgr = ClientBrushManager.getInstance();

        if (!initializedFromHeld) {
            initializedFromHeld = true;
            BrushSnapshot.Entry held = mgr.getHeldBrush(this.mc);
            if (held != null) {
                loadFromEntry(held);
            }
        }

        // Top 3-tab bar: [Schematic] | [Shapes] | [Brush]
        this.buttonList.add(new GuiButton(BTN_TAB_SCHEMATIC, x0, panelTop + 5, 66, 16, "Schematic"));
        this.buttonList.add(new GuiButton(BTN_TAB_SHAPES, x0 + 70, panelTop + 5, 66, 16, "Shapes"));
        GuiButton tabBrush = new GuiButton(BTN_TAB_BRUSH, x0 + 140, panelTop + 5, 66, 16, "\u00a76Brush");
        tabBrush.enabled = false;
        this.buttonList.add(tabBrush);

        // 6 brush types (2x3)
        this.buttonList.add(typeButtons[0] = new GuiButton(BTN_TYPE_SPHERE, x0, panelTop + 44, 66, 18, "Sphere"));
        this.buttonList.add(typeButtons[1] = new GuiButton(BTN_TYPE_CYL, x0 + 70, panelTop + 44, 66, 18, "Cylinder"));
        this.buttonList.add(typeButtons[2] = new GuiButton(BTN_TYPE_CUBOID, x0 + 140, panelTop + 44, 66, 18, "Cuboid"));

        this.buttonList.add(typeButtons[3] = new GuiButton(BTN_TYPE_SMOOTH, x0, panelTop + 64, 66, 18, "Smooth"));
        this.buttonList
            .add(typeButtons[4] = new GuiButton(BTN_TYPE_GRAVITY, x0 + 70, panelTop + 64, 66, 18, "Gravity"));
        this.buttonList
            .add(typeButtons[5] = new GuiButton(BTN_TYPE_CLIPBOARD, x0 + 140, panelTop + 64, 66, 18, "Clipboard"));

        // Radius row + Hollow toggle
        this.buttonList.add(hollowBtn = new GuiButton(BTN_HOLLOW, x0, panelTop + 86, 56, 18, ""));
        this.buttonList.add(new GuiButton(BTN_RAD_M5, x0 + 60, panelTop + 86, 24, 18, "-5"));
        this.buttonList.add(new GuiButton(BTN_RAD_M1, x0 + 86, panelTop + 86, 22, 18, "-1"));
        this.buttonList.add(new GuiButton(BTN_RAD_P1, x0 + 158, panelTop + 86, 22, 18, "+1"));
        this.buttonList.add(new GuiButton(BTN_RAD_P5, x0 + 182, panelTop + 86, 24, 18, "+5"));

        // Height / Iterations / FullY row
        this.buttonList.add(hM5Btn = new GuiButton(BTN_HEIGHT_M5, x0 + 60, panelTop + 107, 24, 18, "-5"));
        this.buttonList.add(hM1Btn = new GuiButton(BTN_HEIGHT_M1, x0 + 86, panelTop + 107, 22, 18, "-1"));
        this.buttonList.add(hP1Btn = new GuiButton(BTN_HEIGHT_P1, x0 + 158, panelTop + 107, 22, 18, "+1"));
        this.buttonList.add(hP5Btn = new GuiButton(BTN_HEIGHT_P5, x0 + 182, panelTop + 107, 24, 18, "+5"));

        // Pattern & Mask inputs
        BrushSnapshot.Entry held = mgr.getHeldBrush(this.mc);
        String prevPat = patternField != null ? patternField.getText()
            : (held != null && !held.getMaterialLabel()
                .isEmpty() ? held.getMaterialLabel() : mgr.getLastPattern());
        String prevMask = maskField != null ? maskField.getText()
            : (held != null ? held.getMaskLabel() : mgr.getLastMask());

        patternField = new GuiTextField(this.fontRendererObj, x0, panelTop + 140, 206, 17);
        patternField.setMaxStringLength(128);
        patternField.setText(prevPat);

        maskField = new GuiTextField(this.fontRendererObj, x0, panelTop + 172, 206, 17);
        maskField.setMaxStringLength(128);
        maskField.setText(prevMask);

        // Preview toggles
        this.buttonList.add(styleBtn = new GuiButton(BTN_STYLE, x0, panelTop + 198, 92, 18, ""));
        this.buttonList.add(previewToggleBtn = new GuiButton(BTN_PREVIEW_TOGGLE, x0 + 95, panelTop + 198, 56, 18, ""));
        this.buttonList.add(rangeBtn = new GuiButton(BTN_RANGE, x0 + 154, panelTop + 198, 52, 18, ""));

        // Bottom actions
        this.buttonList.add(applyBtn = new GuiButton(BTN_APPLY, x0, panelTop + 224, 78, 20, "\u00a7aApply / Bind"));
        this.buttonList.add(new GuiButton(BTN_UNDO, x0 + 82, panelTop + 224, 58, 20, "Undo"));
        this.buttonList.add(unbindBtn = new GuiButton(BTN_UNBIND, x0 + 144, panelTop + 224, 62, 20, "\u00a7cUnbind"));

        mgr.requestSync();
        syncLabels();
    }

    private void loadFromEntry(BrushSnapshot.Entry entry) {
        byte kind = entry.getBrushKind();
        if (kind == BrushSnapshot.KIND_SPHERE || kind == BrushSnapshot.KIND_EXTINGUISH
            || kind == BrushSnapshot.KIND_SHAPED_SPHERE) {
            selectedKind = BrushSnapshot.KIND_SPHERE;
        } else if (kind == BrushSnapshot.KIND_CYLINDER || kind == BrushSnapshot.KIND_SHAPED_CYL) {
            selectedKind = BrushSnapshot.KIND_CYLINDER;
        } else if (kind == BrushSnapshot.KIND_SHAPED_CUBOID) {
            selectedKind = BrushSnapshot.KIND_SHAPED_CUBOID;
        } else if (kind == BrushSnapshot.KIND_SMOOTH) {
            selectedKind = BrushSnapshot.KIND_SMOOTH;
        } else if (kind == BrushSnapshot.KIND_GRAVITY) {
            selectedKind = BrushSnapshot.KIND_GRAVITY;
        } else if (kind == BrushSnapshot.KIND_CLIPBOARD) {
            selectedKind = BrushSnapshot.KIND_CLIPBOARD;
        } else {
            selectedKind = BrushSnapshot.KIND_SPHERE;
        }
        selectedHollow = entry.isHollow();
        selectedRadius = Math.max(1, (int) Math.round(entry.getRadius()));
        selectedHeight = entry.getHeight() == 0 && selectedKind == BrushSnapshot.KIND_CYLINDER ? 1 : entry.getHeight();
        selectedRange = entry.getRange() > 0 ? Math.min(entry.getRange(), 500) : 250;
    }

    private int maxRadiusCap() {
        return WorldEditConfig.Limits.maxBrushRadius > 0 ? WorldEditConfig.Limits.maxBrushRadius : 64;
    }

    private boolean isBindableHeldItem() {
        if (this.mc == null || this.mc.thePlayer == null) {
            return false;
        }
        ItemStack stack = this.mc.thePlayer.getCurrentEquippedItem();
        if (stack == null || stack.getItem() == null) {
            return false;
        }
        int id = Item.getIdFromItem(stack.getItem());
        if (id > 0 && id < 255) {
            return false;
        }
        return !ClientSelectionManager.getInstance()
            .isHoldingWand(this.mc.thePlayer);
    }

    @Override
    public void onGuiClosed() {
        Keyboard.enableRepeatEvents(false);
        ClientBrushManager mgr = ClientBrushManager.getInstance();
        if (patternField != null) mgr.setLastPattern(patternField.getText());
        if (maskField != null) mgr.setLastMask(maskField.getText());
    }

    @Override
    public void updateScreen() {
        if (patternField != null) patternField.updateCursorCounter();
        if (maskField != null) maskField.updateCursorCounter();
        syncLabels();
    }

    private void syncLabels() {
        ClientBrushManager mgr = ClientBrushManager.getInstance();
        String[] labels = { "Sphere", "Cylinder", "Cuboid", "Smooth", "Gravity", "Clipboard" };
        byte[] kinds = { BrushSnapshot.KIND_SPHERE, BrushSnapshot.KIND_CYLINDER, BrushSnapshot.KIND_SHAPED_CUBOID,
            BrushSnapshot.KIND_SMOOTH, BrushSnapshot.KIND_GRAVITY, BrushSnapshot.KIND_CLIPBOARD };
        for (int i = 0; i < typeButtons.length; i++) {
            boolean active = (selectedKind == kinds[i]);
            typeButtons[i].displayString = active ? ("\u00a7a" + labels[i]) : labels[i];
        }

        boolean supportsHollow = (selectedKind == BrushSnapshot.KIND_SPHERE
            || selectedKind == BrushSnapshot.KIND_CYLINDER);
        hollowBtn.enabled = supportsHollow;
        hollowBtn.displayString = selectedKind == BrushSnapshot.KIND_GRAVITY ? (selectedHeight == 1 ? "FullY" : "Local")
            : (selectedHollow ? "\u00a7bHollow" : "\u00a7aFilled");
        if (selectedKind == BrushSnapshot.KIND_GRAVITY) {
            hollowBtn.enabled = true;
        }

        boolean supportsHeight = (selectedKind == BrushSnapshot.KIND_CYLINDER
            || selectedKind == BrushSnapshot.KIND_SMOOTH);
        hM5Btn.enabled = supportsHeight;
        hM1Btn.enabled = supportsHeight;
        hP1Btn.enabled = supportsHeight;
        hP5Btn.enabled = supportsHeight;

        switch (mgr.getVisualStyle()) {
            case GHOST_GRID:
                styleBtn.displayString = "View: Ghost+Grid";
                break;
            case GRID:
                styleBtn.displayString = "View: Grid";
                break;
            case GHOST:
                styleBtn.displayString = "View: Ghost";
                break;
        }
        previewToggleBtn.displayString = mgr.isBrushPreviewEnabled() ? "Prev:\u00a7aON" : "Prev:\u00a7cOFF";
        rangeBtn.displayString = "R:" + selectedRange;

        boolean bindable = isBindableHeldItem();
        applyBtn.enabled = bindable;
        unbindBtn.enabled = mgr.getHeldBrush(this.mc) != null;
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        ClientBrushManager mgr = ClientBrushManager.getInstance();
        ClientPreviewManager previewMgr = ClientPreviewManager.getInstance();
        int maxR = maxRadiusCap();

        switch (button.id) {
            case BTN_TAB_SCHEMATIC:
                if (previewMgr.hasActivePreview() || previewMgr.isLoading()) {
                    previewMgr.openGui(PreviewSyncHandler.GUI_CONTROL);
                } else {
                    previewMgr.openGui(PreviewSyncHandler.GUI_BROWSER);
                }
                return;
            case BTN_TAB_SHAPES:
                previewMgr.openGui(PreviewSyncHandler.GUI_SHAPES);
                return;
            case BTN_TYPE_SPHERE:
                selectedKind = BrushSnapshot.KIND_SPHERE;
                break;
            case BTN_TYPE_CYL:
                selectedKind = BrushSnapshot.KIND_CYLINDER;
                if (selectedHeight == 0) selectedHeight = 3;
                break;
            case BTN_TYPE_CUBOID:
                selectedKind = BrushSnapshot.KIND_SHAPED_CUBOID;
                break;
            case BTN_TYPE_SMOOTH:
                selectedKind = BrushSnapshot.KIND_SMOOTH;
                selectedHeight = Math.max(1, Math.min(10, selectedHeight <= 0 ? 4 : selectedHeight));
                break;
            case BTN_TYPE_GRAVITY:
                selectedKind = BrushSnapshot.KIND_GRAVITY;
                selectedHeight = selectedHeight == 1 ? 1 : 0;
                break;
            case BTN_TYPE_CLIPBOARD:
                selectedKind = BrushSnapshot.KIND_CLIPBOARD;
                break;
            case BTN_HOLLOW:
                if (selectedKind == BrushSnapshot.KIND_GRAVITY) {
                    selectedHeight = selectedHeight == 1 ? 0 : 1;
                } else {
                    selectedHollow = !selectedHollow;
                }
                break;
            case BTN_RAD_M5:
                selectedRadius = Math.max(1, selectedRadius - 5);
                break;
            case BTN_RAD_M1:
                selectedRadius = Math.max(1, selectedRadius - 1);
                break;
            case BTN_RAD_P1:
                selectedRadius = Math.min(maxR, selectedRadius + 1);
                break;
            case BTN_RAD_P5:
                selectedRadius = Math.min(maxR, selectedRadius + 5);
                break;
            case BTN_HEIGHT_M5:
                adjustHeight(-5, maxR);
                break;
            case BTN_HEIGHT_M1:
                adjustHeight(-1, maxR);
                break;
            case BTN_HEIGHT_P1:
                adjustHeight(1, maxR);
                break;
            case BTN_HEIGHT_P5:
                adjustHeight(5, maxR);
                break;
            case BTN_STYLE:
                mgr.cycleVisualStyle();
                break;
            case BTN_PREVIEW_TOGGLE:
                mgr.toggleBrushPreview();
                break;
            case BTN_RANGE:
                if (selectedRange <= 100) {
                    selectedRange = 250;
                } else if (selectedRange <= 250) {
                    selectedRange = 500;
                } else {
                    selectedRange = 100;
                }
                break;
            case BTN_APPLY:
                mgr.configureBrush(
                    selectedKind,
                    selectedHollow,
                    selectedRadius,
                    selectedHeight,
                    selectedRange,
                    patternField != null ? patternField.getText() : "stone",
                    maskField != null ? maskField.getText() : "");
                break;
            case BTN_UNDO:
                mgr.undo();
                break;
            case BTN_UNBIND:
                mgr.unbindBrush();
                break;
            default:
                break;
        }
        syncLabels();
    }

    private void adjustHeight(int delta, int maxR) {
        if (selectedKind == BrushSnapshot.KIND_SMOOTH) {
            selectedHeight = Math.max(1, Math.min(10, selectedHeight + delta));
        } else if (selectedKind == BrushSnapshot.KIND_CYLINDER) {
            int next = selectedHeight + delta;
            if (next == 0) {
                next = delta > 0 ? 1 : -1;
            }
            selectedHeight = Math.max(-maxR, Math.min(maxR, next));
        }
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) {
        if (patternField != null && patternField.isFocused()) {
            if (keyCode == Keyboard.KEY_ESCAPE) {
                patternField.setFocused(false);
                return;
            }
            if (keyCode == Keyboard.KEY_TAB && maskField != null) {
                patternField.setFocused(false);
                maskField.setFocused(true);
                return;
            }
            patternField.textboxKeyTyped(typedChar, keyCode);
            return;
        }
        if (maskField != null && maskField.isFocused()) {
            if (keyCode == Keyboard.KEY_ESCAPE) {
                maskField.setFocused(false);
                return;
            }
            if (keyCode == Keyboard.KEY_TAB && patternField != null) {
                maskField.setFocused(false);
                patternField.setFocused(true);
                return;
            }
            maskField.textboxKeyTyped(typedChar, keyCode);
            return;
        }
        if (keyCode == Keyboard.KEY_ESCAPE) {
            this.mc.displayGuiScreen(null);
            return;
        }
        super.keyTyped(typedChar, keyCode);
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) {
        super.mouseClicked(mouseX, mouseY, mouseButton);
        if (patternField != null) patternField.mouseClicked(mouseX, mouseY, mouseButton);
        if (maskField != null) maskField.mouseClicked(mouseX, mouseY, mouseButton);
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawRect(panelLeft, panelTop, panelLeft + PANEL_WIDTH, panelTop + PANEL_HEIGHT, 0xCC12161E);
        drawHorizontalLine(panelLeft, panelLeft + PANEL_WIDTH - 1, panelTop, 0xFFD99029);
        drawHorizontalLine(panelLeft, panelLeft + PANEL_WIDTH - 1, panelTop + PANEL_HEIGHT - 1, 0xFFD99029);
        drawVerticalLine(panelLeft, panelTop, panelTop + PANEL_HEIGHT - 1, 0xFFD99029);
        drawVerticalLine(panelLeft + PANEL_WIDTH - 1, panelTop, panelTop + PANEL_HEIGHT - 1, 0xFFD99029);

        int x0 = panelLeft + 8;
        String heldLine;
        if (!isBindableHeldItem()) {
            heldLine = "\u00a7eHold a tool item (not block/wand)";
        } else {
            ItemStack heldStack = this.mc.thePlayer.getCurrentEquippedItem();
            BrushSnapshot.Entry active = ClientBrushManager.getInstance()
                .getHeldBrush(this.mc);
            heldLine = "\u00a77Item: \u00a7f" + heldStack.getDisplayName()
                + (active != null ? " \u00a7a[" + active.getBrushLabel() + "]" : " \u00a77(unbound)");
        }
        drawString(
            this.fontRendererObj,
            this.fontRendererObj.trimStringToWidth(heldLine, 206),
            x0,
            panelTop + 28,
            0xFFFFFF);

        drawCenteredString(this.fontRendererObj, "R: \u00a7f" + selectedRadius, x0 + 133, panelTop + 91, 0xDDDDDD);

        String hLabel = selectedKind == BrushSnapshot.KIND_SMOOTH ? ("Iter: \u00a7f" + selectedHeight)
            : (selectedKind == BrushSnapshot.KIND_CYLINDER ? ("H: \u00a7f" + selectedHeight)
                : (selectedKind == BrushSnapshot.KIND_GRAVITY ? (selectedHeight == 1 ? "\u00a7eFull Y" : "\u00a77Local")
                    : "\u00a78H: --"));
        drawString(
            this.fontRendererObj,
            selectedKind == BrushSnapshot.KIND_SMOOTH ? "Iter:" : "Height:",
            x0,
            panelTop + 112,
            0xBBBBBB);
        drawCenteredString(this.fontRendererObj, hLabel, x0 + 133, panelTop + 112, 0xDDDDDD);

        drawString(this.fontRendererObj, "Block / Pattern (e.g. stone, 50%stone,0):", x0, panelTop + 129, 0xBBBBBB);
        drawString(this.fontRendererObj, "Mask (blank = none, e.g. air, grass):", x0, panelTop + 161, 0xBBBBBB);

        if (patternField != null) patternField.drawTextBox();
        if (maskField != null) maskField.drawTextBox();

        drawCenteredString(
            this.fontRendererObj,
            "\u00a77Right-click to apply  |  Max R: " + maxRadiusCap(),
            panelLeft + PANEL_WIDTH / 2,
            panelTop + 248,
            0xAAAAAA);

        super.drawScreen(mouseX, mouseY, partialTicks);
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }
}
