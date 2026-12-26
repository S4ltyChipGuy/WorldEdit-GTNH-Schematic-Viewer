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
import java.util.Locale;

import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

import org.lwjgl.input.Keyboard;

import com.sk89q.worldedit.forge.WorldEditConfig;
import com.sk89q.worldedit.forge.gui.ClientBlockCatalog.ResolvedToken;
import com.sk89q.worldedit.forge.preview.BrushSnapshot;
import com.sk89q.worldedit.forge.preview.client.ClientBrushManager;
import com.sk89q.worldedit.forge.preview.client.ClientClipboardManager;
import com.sk89q.worldedit.forge.preview.client.ClientPreviewManager;
import com.sk89q.worldedit.forge.preview.client.ClientSelectionManager;
import com.sk89q.worldedit.forge.preview.net.PacketBrushAction;
import com.sk89q.worldedit.session.PreviewSyncHandler;

/**
 * Advanced left-side Brush configurator and live preview control panel unified under the {@code V} key alongside
 * Schematic, Clipboard, and Shapes / Wand tabs. Features live GTNH block icons, a full searchable block picker,
 * plain-English target mask presets, and Clipboard brush flags.
 */
public class GuiBrushControl extends GuiScreen {

    private static final int PANEL_WIDTH = 248;
    private static final int PANEL_HEIGHT = 310;

    private static final int BTN_TAB_SCHEMATIC = 1;
    private static final int BTN_TAB_SHAPES = 2;
    private static final int BTN_TAB_BRUSH = 3;
    private static final int BTN_TAB_CLIPBOARD = 4;

    private static final int BTN_TYPE_SPHERE = 10;
    private static final int BTN_TYPE_CYL = 11;
    private static final int BTN_TYPE_CUBOID = 12;
    private static final int BTN_TYPE_ERASE = 13;
    private static final int BTN_TYPE_SMOOTH = 14;
    private static final int BTN_TYPE_GRAVITY = 15;
    private static final int BTN_TYPE_EXTINGUISH = 16;
    private static final int BTN_TYPE_CLIPBOARD = 17;

    private static final int BTN_HOLLOW = 20;
    private static final int BTN_RAD_M5 = 21;
    private static final int BTN_RAD_M1 = 22;
    private static final int BTN_RAD_P1 = 23;
    private static final int BTN_RAD_P5 = 24;

    private static final int BTN_CLIP_IGNORE_AIR = 25;
    private static final int BTN_CLIP_ORIGIN = 26;

    private static final int BTN_HEIGHT_M5 = 30;
    private static final int BTN_HEIGHT_M1 = 31;
    private static final int BTN_HEIGHT_P1 = 32;
    private static final int BTN_HEIGHT_P5 = 33;

    private static final int BTN_PAT_PICK = 35;
    private static final int BTN_PAT_AIR = 36;

    private static final int BTN_MASK_ALL = 40;
    private static final int BTN_MASK_AIR = 41;
    private static final int BTN_MASK_NONAIR = 42;
    private static final int BTN_MASK_CUSTOM = 43;
    private static final int BTN_MASK_INVERT = 44;
    private static final int BTN_MASK_PICK = 45;

    private static final int BTN_STYLE = 50;
    private static final int BTN_PREVIEW_TOGGLE = 51;
    private static final int BTN_ALPHA = 52;
    private static final int BTN_RANGE = 53;

    private static final int BTN_APPLY = 60;
    private static final int BTN_UNDO = 61;
    private static final int BTN_UNBIND = 62;

    private static final int MASK_ALL = 0;
    private static final int MASK_AIR_ONLY = 1;
    private static final int MASK_NON_AIR = 2;
    private static final int MASK_CUSTOM = 3;

    private int panelLeft;
    private int panelTop;

    private byte selectedKind = BrushSnapshot.KIND_SPHERE;
    private boolean eraseMode = false;
    private boolean selectedHollow = false;
    private int selectedRadius = 3;
    private int selectedHeight = 3;
    private int selectedRange = 250;
    private boolean clipIgnoreAir = true;
    private boolean clipUseOrigin = false;
    private int maskPreset = MASK_ALL;
    private boolean maskInvert = false;
    private boolean initializedFromHeld = false;

    private String patternTextCache;
    private String maskTextCache;

    private GuiTextField patternField;
    private GuiTextField maskField;
    private final GuiButton[] typeButtons = new GuiButton[8];
    private final GuiButton[] maskPresetButtons = new GuiButton[4];

    private GuiButton hollowBtn;
    private GuiButton radM5Btn;
    private GuiButton radM1Btn;
    private GuiButton radP1Btn;
    private GuiButton radP5Btn;
    private GuiButton clipAirBtn;
    private GuiButton clipOriginBtn;
    private GuiButton hM5Btn;
    private GuiButton hM1Btn;
    private GuiButton hP1Btn;
    private GuiButton hP5Btn;

    private GuiButton patPickBtn;
    private GuiButton patAirBtn;
    private GuiButton maskInvertBtn;
    private GuiButton maskPickBtn;

    private GuiButton styleBtn;
    private GuiButton previewToggleBtn;
    private GuiButton alphaBtn;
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
            } else {
                patternTextCache = mgr.getLastPattern();
                maskTextCache = mgr.getLastMask();
                syncMaskPresetFromText(maskTextCache);
            }
        }

        if (ClientClipboardManager.getInstance()
            .consumePendingBrushClipboardTab()) {
            selectedKind = BrushSnapshot.KIND_CLIPBOARD;
            eraseMode = false;
        }

        // Top 4-tab bar: [Schem] | [Clip] | [Shapes] | [Brush]
        this.buttonList.add(new GuiButton(BTN_TAB_SCHEMATIC, x0, panelTop + 5, 55, 16, "Schem"));
        this.buttonList.add(new GuiButton(BTN_TAB_CLIPBOARD, x0 + 58, panelTop + 5, 50, 16, "Clip"));
        this.buttonList.add(new GuiButton(BTN_TAB_SHAPES, x0 + 111, panelTop + 5, 59, 16, "Shapes"));
        GuiButton tabBrush = new GuiButton(BTN_TAB_BRUSH, x0 + 173, panelTop + 5, 59, 16, "\u00a76Brush");
        tabBrush.enabled = false;
        this.buttonList.add(tabBrush);

        // 8 brush modes (2x4)
        this.buttonList.add(typeButtons[0] = new GuiButton(BTN_TYPE_SPHERE, x0, panelTop + 36, 56, 17, "Sphere"));
        this.buttonList.add(typeButtons[1] = new GuiButton(BTN_TYPE_CYL, x0 + 58, panelTop + 36, 56, 17, "Cylinder"));
        this.buttonList.add(typeButtons[2] = new GuiButton(BTN_TYPE_CUBOID, x0 + 116, panelTop + 36, 56, 17, "Cuboid"));
        this.buttonList.add(typeButtons[3] = new GuiButton(BTN_TYPE_ERASE, x0 + 174, panelTop + 36, 58, 17, "Erase"));

        this.buttonList.add(typeButtons[4] = new GuiButton(BTN_TYPE_SMOOTH, x0, panelTop + 55, 56, 17, "Smooth"));
        this.buttonList
            .add(typeButtons[5] = new GuiButton(BTN_TYPE_GRAVITY, x0 + 58, panelTop + 55, 56, 17, "Gravity"));
        this.buttonList
            .add(typeButtons[6] = new GuiButton(BTN_TYPE_EXTINGUISH, x0 + 116, panelTop + 55, 56, 17, "Exting."));
        this.buttonList
            .add(typeButtons[7] = new GuiButton(BTN_TYPE_CLIPBOARD, x0 + 174, panelTop + 55, 58, 17, "Clipbrd"));

        // Radius row + Hollow / Gravity FullY toggle
        this.buttonList.add(hollowBtn = new GuiButton(BTN_HOLLOW, x0, panelTop + 75, 56, 17, ""));
        this.buttonList.add(radM5Btn = new GuiButton(BTN_RAD_M5, x0 + 60, panelTop + 75, 24, 17, "-5"));
        this.buttonList.add(radM1Btn = new GuiButton(BTN_RAD_M1, x0 + 86, panelTop + 75, 22, 17, "-1"));
        this.buttonList.add(radP1Btn = new GuiButton(BTN_RAD_P1, x0 + 184, panelTop + 75, 22, 17, "+1"));
        this.buttonList.add(radP5Btn = new GuiButton(BTN_RAD_P5, x0 + 208, panelTop + 75, 24, 17, "+5"));

        // Clipboard options (shown in place of radius/height when Clipboard is active)
        this.buttonList.add(clipAirBtn = new GuiButton(BTN_CLIP_IGNORE_AIR, x0, panelTop + 75, 114, 17, ""));
        this.buttonList.add(clipOriginBtn = new GuiButton(BTN_CLIP_ORIGIN, x0 + 118, panelTop + 75, 114, 17, ""));

        // Height / Iterations row
        this.buttonList.add(hM5Btn = new GuiButton(BTN_HEIGHT_M5, x0 + 60, panelTop + 94, 24, 17, "-5"));
        this.buttonList.add(hM1Btn = new GuiButton(BTN_HEIGHT_M1, x0 + 86, panelTop + 94, 22, 17, "-1"));
        this.buttonList.add(hP1Btn = new GuiButton(BTN_HEIGHT_P1, x0 + 184, panelTop + 94, 22, 17, "+1"));
        this.buttonList.add(hP5Btn = new GuiButton(BTN_HEIGHT_P5, x0 + 208, panelTop + 94, 24, 17, "+5"));

        // Section 1: Paint Block (what to place)
        String patInit = patternTextCache != null ? patternTextCache : mgr.getLastPattern();
        patternField = new GuiTextField(this.fontRendererObj, x0, panelTop + 126, 154, 17);
        patternField.setMaxStringLength(128);
        patternField.setText(patInit);
        this.buttonList.add(patPickBtn = new GuiButton(BTN_PAT_PICK, x0 + 158, panelTop + 125, 38, 19, "Pick"));
        this.buttonList.add(patAirBtn = new GuiButton(BTN_PAT_AIR, x0 + 199, panelTop + 125, 33, 19, "Air"));

        // Section 2: Target Filter / Mask (what can be replaced)
        this.buttonList.add(maskPresetButtons[0] = new GuiButton(BTN_MASK_ALL, x0, panelTop + 184, 42, 17, "All"));
        this.buttonList
            .add(maskPresetButtons[1] = new GuiButton(BTN_MASK_AIR, x0 + 45, panelTop + 184, 62, 17, "Air Only"));
        this.buttonList
            .add(maskPresetButtons[2] = new GuiButton(BTN_MASK_NONAIR, x0 + 110, panelTop + 184, 62, 17, "Non-Air"));
        this.buttonList
            .add(maskPresetButtons[3] = new GuiButton(BTN_MASK_CUSTOM, x0 + 175, panelTop + 184, 57, 17, "Custom"));

        String maskInit = maskTextCache != null ? maskTextCache : mgr.getLastMask();
        this.buttonList.add(maskInvertBtn = new GuiButton(BTN_MASK_INVERT, x0, panelTop + 203, 42, 19, "NOT"));
        maskField = new GuiTextField(this.fontRendererObj, x0 + 45, panelTop + 204, 146, 17);
        maskField.setMaxStringLength(128);
        maskField.setText(maskInit);
        this.buttonList.add(maskPickBtn = new GuiButton(BTN_MASK_PICK, x0 + 194, panelTop + 203, 38, 19, "Pick"));

        // Preview controls
        this.buttonList.add(styleBtn = new GuiButton(BTN_STYLE, x0, panelTop + 252, 88, 17, ""));
        this.buttonList.add(previewToggleBtn = new GuiButton(BTN_PREVIEW_TOGGLE, x0 + 91, panelTop + 252, 52, 17, ""));
        this.buttonList.add(alphaBtn = new GuiButton(BTN_ALPHA, x0 + 146, panelTop + 252, 44, 17, ""));
        this.buttonList.add(rangeBtn = new GuiButton(BTN_RANGE, x0 + 193, panelTop + 252, 39, 17, ""));

        // Bottom actions
        this.buttonList.add(applyBtn = new GuiButton(BTN_APPLY, x0, panelTop + 274, 88, 19, "\u00a7aApply / Bind"));
        this.buttonList.add(new GuiButton(BTN_UNDO, x0 + 92, panelTop + 274, 66, 19, "Undo"));
        this.buttonList.add(unbindBtn = new GuiButton(BTN_UNBIND, x0 + 162, panelTop + 274, 70, 19, "\u00a7cUnbind"));

        mgr.requestSync();
        syncLabels();
    }

    private void loadFromEntry(BrushSnapshot.Entry entry) {
        byte kind = entry.getBrushKind();
        eraseMode = false;
        if (kind == BrushSnapshot.KIND_EXTINGUISH) {
            selectedKind = BrushSnapshot.KIND_EXTINGUISH;
        } else if (kind == BrushSnapshot.KIND_SPHERE || kind == BrushSnapshot.KIND_SHAPED_SPHERE) {
            selectedKind = BrushSnapshot.KIND_SPHERE;
            String mat = entry.getMaterialLabel()
                .trim()
                .toLowerCase(Locale.ROOT);
            if ("air".equals(mat) || "0".equals(mat) || "0:0".equals(mat)) {
                eraseMode = true;
            }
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
        patternTextCache = entry.getMaterialLabel()
            .isEmpty()
                ? ClientBrushManager.getInstance()
                    .getLastPattern()
                : entry.getMaterialLabel();
        maskTextCache = entry.getMaskLabel();
        syncMaskPresetFromText(maskTextCache);
    }

    private void syncMaskPresetFromText(String raw) {
        String trimmed = raw != null ? raw.trim() : "";
        String lower = trimmed.toLowerCase(Locale.ROOT);
        if (lower.isEmpty()) {
            maskPreset = MASK_ALL;
            maskInvert = false;
        } else if ("air".equals(lower) || "0".equals(lower) || "0:0".equals(lower)) {
            maskPreset = MASK_AIR_ONLY;
            maskInvert = false;
        } else if ("#existing".equals(lower) || "!air".equals(lower) || "!0".equals(lower)) {
            maskPreset = MASK_NON_AIR;
            maskInvert = false;
        } else {
            maskPreset = MASK_CUSTOM;
            maskInvert = trimmed.startsWith("!");
        }
    }

    private boolean isBlockBrush() {
        return selectedKind == BrushSnapshot.KIND_SPHERE || selectedKind == BrushSnapshot.KIND_CYLINDER
            || selectedKind == BrushSnapshot.KIND_SHAPED_CUBOID;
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
        if (patternField != null) {
            patternTextCache = patternField.getText();
            mgr.setLastPattern(patternTextCache);
        }
        if (maskField != null) {
            maskTextCache = maskField.getText();
            mgr.setLastMask(maskTextCache);
        }
    }

    @Override
    public void updateScreen() {
        if (patternField != null) patternField.updateCursorCounter();
        if (maskField != null) maskField.updateCursorCounter();
        syncLabels();
    }

    private void syncLabels() {
        ClientBrushManager mgr = ClientBrushManager.getInstance();
        String[] labels = { "Sphere", "Cylinder", "Cuboid", "Erase", "Smooth", "Gravity", "Exting.", "Clipbrd" };
        boolean[] actives = { selectedKind == BrushSnapshot.KIND_SPHERE && !eraseMode,
            selectedKind == BrushSnapshot.KIND_CYLINDER, selectedKind == BrushSnapshot.KIND_SHAPED_CUBOID,
            selectedKind == BrushSnapshot.KIND_SPHERE && eraseMode, selectedKind == BrushSnapshot.KIND_SMOOTH,
            selectedKind == BrushSnapshot.KIND_GRAVITY, selectedKind == BrushSnapshot.KIND_EXTINGUISH,
            selectedKind == BrushSnapshot.KIND_CLIPBOARD };
        for (int i = 0; i < typeButtons.length; i++) {
            typeButtons[i].displayString = actives[i] ? ("\u00a7a" + labels[i]) : labels[i];
        }

        boolean isClip = (selectedKind == BrushSnapshot.KIND_CLIPBOARD);
        hollowBtn.visible = !isClip;
        radM5Btn.visible = !isClip;
        radM1Btn.visible = !isClip;
        radP1Btn.visible = !isClip;
        radP5Btn.visible = !isClip;
        hM5Btn.visible = !isClip;
        hM1Btn.visible = !isClip;
        hP1Btn.visible = !isClip;
        hP5Btn.visible = !isClip;

        clipAirBtn.visible = isClip;
        clipOriginBtn.visible = isClip;
        clipAirBtn.displayString = clipIgnoreAir ? "Skip Air: \u00a7aON" : "Skip Air: \u00a7cOFF";
        clipOriginBtn.displayString = clipUseOrigin ? "Pos: \u00a7bCopyOrigin" : "Pos: \u00a7aCentered";

        if (!isClip) {
            boolean supportsHollow = (selectedKind == BrushSnapshot.KIND_SPHERE
                || selectedKind == BrushSnapshot.KIND_CYLINDER);
            hollowBtn.enabled = supportsHollow || selectedKind == BrushSnapshot.KIND_GRAVITY;
            hollowBtn.displayString = selectedKind == BrushSnapshot.KIND_GRAVITY
                ? (selectedHeight == 1 ? "\u00a7eFullY" : "Local")
                : (selectedHollow ? "\u00a7bHollow" : "\u00a7aFilled");

            boolean supportsHeight = (selectedKind == BrushSnapshot.KIND_CYLINDER
                || selectedKind == BrushSnapshot.KIND_SMOOTH);
            hM5Btn.enabled = supportsHeight;
            hM1Btn.enabled = supportsHeight;
            hP1Btn.enabled = supportsHeight;
            hP5Btn.enabled = supportsHeight;
        }

        boolean blockMode = isBlockBrush();
        patPickBtn.enabled = blockMode;
        patAirBtn.enabled = blockMode;
        if (patternField != null) {
            patternField.setEnabled(blockMode);
        }

        boolean maskEditable = (selectedKind != BrushSnapshot.KIND_EXTINGUISH);
        String[] maskNames = { "All", "Air Only", "Non-Air", "Custom" };
        for (int i = 0; i < maskPresetButtons.length; i++) {
            maskPresetButtons[i].enabled = maskEditable;
            maskPresetButtons[i].displayString = (maskEditable && maskPreset == i) ? ("\u00a7b" + maskNames[i])
                : maskNames[i];
        }

        boolean customMask = maskEditable && maskPreset == MASK_CUSTOM;
        maskInvertBtn.enabled = customMask;
        maskInvertBtn.displayString = maskInvert ? "\u00a7cNOT !" : "ONLY";
        maskPickBtn.enabled = customMask;
        if (maskField != null) {
            maskField.setEnabled(customMask);
        }

        switch (mgr.getVisualStyle()) {
            case GHOST_GRID:
                styleBtn.displayString = "Ghost+Grid";
                break;
            case GRID:
                styleBtn.displayString = "Grid Only";
                break;
            case GHOST:
                styleBtn.displayString = "Ghost Only";
                break;
        }
        previewToggleBtn.displayString = mgr.isBrushPreviewEnabled() ? "Prev:\u00a7aON" : "Prev:\u00a7cOFF";
        alphaBtn.displayString = "A:" + Math.round(mgr.getGhostOpacity() * 100.0F) + "%";
        rangeBtn.displayString = "R:" + selectedRange;

        applyBtn.enabled = isBindableHeldItem();
        unbindBtn.enabled = mgr.getHeldBrush(this.mc) != null;
    }

    private String effectiveMaskString() {
        if (selectedKind == BrushSnapshot.KIND_EXTINGUISH) {
            return "fire";
        }
        switch (maskPreset) {
            case MASK_AIR_ONLY:
                return "air";
            case MASK_NON_AIR:
                return "#existing";
            case MASK_CUSTOM: {
                String raw = maskField != null ? maskField.getText()
                    .trim() : "";
                if (raw.isEmpty()) {
                    return "";
                }
                if (maskInvert && !raw.startsWith("!")) {
                    return "!" + raw;
                }
                if (!maskInvert && raw.startsWith("!")) {
                    return raw.substring(1)
                        .trim();
                }
                return raw;
            }
            case MASK_ALL:
            default:
                return "";
        }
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
            case BTN_TAB_CLIPBOARD:
                previewMgr.openGui(PreviewSyncHandler.GUI_CLIPBOARD);
                return;
            case BTN_TAB_SHAPES:
                previewMgr.openGui(PreviewSyncHandler.GUI_SHAPES);
                return;
            case BTN_TYPE_SPHERE:
                selectedKind = BrushSnapshot.KIND_SPHERE;
                if (eraseMode) {
                    eraseMode = false;
                    setPatternText("stone");
                }
                break;
            case BTN_TYPE_CYL:
                selectedKind = BrushSnapshot.KIND_CYLINDER;
                eraseMode = false;
                if (selectedHeight == 0) selectedHeight = 3;
                break;
            case BTN_TYPE_CUBOID:
                selectedKind = BrushSnapshot.KIND_SHAPED_CUBOID;
                eraseMode = false;
                break;
            case BTN_TYPE_ERASE:
                selectedKind = BrushSnapshot.KIND_SPHERE;
                eraseMode = true;
                setPatternText("air");
                break;
            case BTN_TYPE_SMOOTH:
                selectedKind = BrushSnapshot.KIND_SMOOTH;
                eraseMode = false;
                selectedHeight = Math.max(1, Math.min(10, selectedHeight <= 0 ? 4 : selectedHeight));
                break;
            case BTN_TYPE_GRAVITY:
                selectedKind = BrushSnapshot.KIND_GRAVITY;
                eraseMode = false;
                selectedHeight = selectedHeight == 1 ? 1 : 0;
                break;
            case BTN_TYPE_EXTINGUISH:
                selectedKind = BrushSnapshot.KIND_EXTINGUISH;
                eraseMode = false;
                break;
            case BTN_TYPE_CLIPBOARD:
                selectedKind = BrushSnapshot.KIND_CLIPBOARD;
                eraseMode = false;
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
            case BTN_CLIP_IGNORE_AIR:
                clipIgnoreAir = !clipIgnoreAir;
                break;
            case BTN_CLIP_ORIGIN:
                clipUseOrigin = !clipUseOrigin;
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
            case BTN_PAT_PICK:
                cacheFields();
                this.mc.displayGuiScreen(new GuiBlockPicker(this, "Pick Paint Block (GTNH)", true, true, (tok, mix) -> {
                    String current = patternTextCache != null ? patternTextCache.trim() : "";
                    if (mix && !current.isEmpty()) {
                        patternTextCache = current + "," + tok;
                    } else {
                        patternTextCache = tok;
                    }
                    eraseMode = "air".equalsIgnoreCase(patternTextCache) && selectedKind == BrushSnapshot.KIND_SPHERE;
                    mgr.setLastPattern(patternTextCache);
                }));
                return;
            case BTN_PAT_AIR:
                setPatternText("air");
                if (selectedKind == BrushSnapshot.KIND_SPHERE) {
                    eraseMode = true;
                }
                break;
            case BTN_MASK_ALL:
                maskPreset = MASK_ALL;
                maskInvert = false;
                setMaskText("");
                break;
            case BTN_MASK_AIR:
                maskPreset = MASK_AIR_ONLY;
                maskInvert = false;
                setMaskText("air");
                break;
            case BTN_MASK_NONAIR:
                maskPreset = MASK_NON_AIR;
                maskInvert = false;
                setMaskText("#existing");
                break;
            case BTN_MASK_CUSTOM:
                maskPreset = MASK_CUSTOM;
                if (maskField != null) {
                    String cur = maskField.getText()
                        .trim();
                    if ("#existing".equalsIgnoreCase(cur)) {
                        setMaskText("");
                    }
                    maskField.setFocused(true);
                }
                break;
            case BTN_MASK_INVERT:
                maskInvert = !maskInvert;
                if (maskField != null) {
                    String cur = maskField.getText()
                        .trim();
                    if (maskInvert && !cur.isEmpty() && !cur.startsWith("!")) {
                        setMaskText("!" + cur);
                    } else if (!maskInvert && cur.startsWith("!")) {
                        setMaskText(
                            cur.substring(1)
                                .trim());
                    }
                }
                break;
            case BTN_MASK_PICK:
                cacheFields();
                this.mc.displayGuiScreen(new GuiBlockPicker(this, "Pick Target Mask Block", true, true, (tok, mix) -> {
                    maskPreset = MASK_CUSTOM;
                    String rawCur = maskTextCache != null ? maskTextCache.trim() : "";
                    boolean inv = maskInvert || rawCur.startsWith("!");
                    String base = rawCur.startsWith("!") ? rawCur.substring(1)
                        .trim() : rawCur;
                    String nextBody = (mix && !base.isEmpty()) ? (base + "," + tok) : tok;
                    maskInvert = inv;
                    maskTextCache = inv ? ("!" + nextBody) : nextBody;
                    mgr.setLastMask(maskTextCache);
                }));
                return;
            case BTN_STYLE:
                mgr.cycleVisualStyle();
                break;
            case BTN_PREVIEW_TOGGLE:
                mgr.toggleBrushPreview();
                break;
            case BTN_ALPHA:
                mgr.cycleGhostOpacity();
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
            case BTN_APPLY: {
                byte flags = 0;
                if (clipIgnoreAir) flags |= PacketBrushAction.FLAG_CLIP_IGNORE_AIR;
                if (clipUseOrigin) flags |= PacketBrushAction.FLAG_CLIP_USE_ORIGIN;
                String pat = eraseMode ? "air" : (patternField != null ? patternField.getText() : "stone");
                mgr.configureBrush(
                    selectedKind,
                    selectedHollow,
                    flags,
                    selectedRadius,
                    selectedHeight,
                    selectedRange,
                    pat,
                    effectiveMaskString());
                break;
            }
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

    private void cacheFields() {
        if (patternField != null) patternTextCache = patternField.getText();
        if (maskField != null) maskTextCache = maskField.getText();
    }

    private void setPatternText(String text) {
        patternTextCache = text;
        if (patternField != null) patternField.setText(text);
    }

    private void setMaskText(String text) {
        maskTextCache = text;
        if (maskField != null) maskField.setText(text);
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
            if (keyCode == Keyboard.KEY_TAB && maskField != null && maskField.getVisible()) {
                patternField.setFocused(false);
                if (maskPreset == MASK_CUSTOM) {
                    maskField.setFocused(true);
                }
                return;
            }
            patternField.textboxKeyTyped(typedChar, keyCode);
            patternTextCache = patternField.getText();
            eraseMode = "air".equalsIgnoreCase(patternTextCache.trim()) && selectedKind == BrushSnapshot.KIND_SPHERE;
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
            maskTextCache = maskField.getText();
            maskInvert = maskTextCache.trim()
                .startsWith("!");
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
        if (patternField != null && isBlockBrush()) patternField.mouseClicked(mouseX, mouseY, mouseButton);
        if (maskField != null && selectedKind != BrushSnapshot.KIND_EXTINGUISH && maskPreset == MASK_CUSTOM) {
            maskField.mouseClicked(mouseX, mouseY, mouseButton);
        }
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawRect(panelLeft, panelTop, panelLeft + PANEL_WIDTH, panelTop + PANEL_HEIGHT, 0xCC12161E);
        drawHorizontalLine(panelLeft, panelLeft + PANEL_WIDTH - 1, panelTop, 0xFFD99029);
        drawHorizontalLine(panelLeft, panelLeft + PANEL_WIDTH - 1, panelTop + PANEL_HEIGHT - 1, 0xFFD99029);
        drawVerticalLine(panelLeft, panelTop, panelTop + PANEL_HEIGHT - 1, 0xFFD99029);
        drawVerticalLine(panelLeft + PANEL_WIDTH - 1, panelTop, panelTop + PANEL_HEIGHT - 1, 0xFFD99029);

        int x0 = panelLeft + 8;
        int innerW = PANEL_WIDTH - 16;

        String heldLine;
        int heldColor;
        ItemStack heldStack = this.mc != null && this.mc.thePlayer != null ? this.mc.thePlayer.getCurrentEquippedItem()
            : null;
        if (!isBindableHeldItem()) {
            heldLine = "Hold a non-block tool (stick, arrow, ...)";
            heldColor = 0xFFCC66;
        } else {
            BrushSnapshot.Entry bound = ClientBrushManager.getInstance()
                .getHeldBrush(this.mc);
            heldLine = "Tool: " + heldStack.getDisplayName() + (bound != null ? " \u00a7a[Bound]" : " \u00a77[Free]");
            heldColor = 0xFFFFFF;
        }
        this.fontRendererObj.drawStringWithShadow(
            this.fontRendererObj.trimStringToWidth(heldLine, innerW),
            x0,
            panelTop + 24,
            heldColor);

        if (selectedKind != BrushSnapshot.KIND_CLIPBOARD) {
            drawCenteredString(this.fontRendererObj, "R: " + selectedRadius, x0 + 146, panelTop + 79, 0xFFFFFF);
            String hLabel;
            String hVal;
            if (selectedKind == BrushSnapshot.KIND_CYLINDER) {
                hLabel = "Height:";
                hVal = String.valueOf(selectedHeight);
            } else if (selectedKind == BrushSnapshot.KIND_SMOOTH) {
                hLabel = "Iter:";
                hVal = selectedHeight + "x";
            } else {
                hLabel = "Height:";
                hVal = "-";
            }
            this.fontRendererObj.drawStringWithShadow(hLabel, x0 + 2, panelTop + 98, 0xBBBBBB);
            drawCenteredString(this.fontRendererObj, hVal, x0 + 146, panelTop + 98, 0xFFFFFF);
        } else {
            this.fontRendererObj
                .drawStringWithShadow("Clipboard pastes your copied 3D blocks!", x0 + 2, panelTop + 98, 0x7FE3FF);
        }

        // Section 1: Paint Block
        this.fontRendererObj.drawStringWithShadow("Paint Block (what to place):", x0, panelTop + 115, 0xFFD37A);
        if (patternField != null) {
            patternField.drawTextBox();
        }
        drawPaintPreviewBar(x0, panelTop + 146, innerW);

        // Section 2: Target Filter / Mask
        this.fontRendererObj.drawStringWithShadow("Target Filter / Mask (replaces):", x0, panelTop + 173, 0x7FE3FF);
        if (maskField != null) {
            maskField.drawTextBox();
        }
        drawMaskExplanationBar(x0, panelTop + 225, innerW);

        drawCenteredString(
            this.fontRendererObj,
            "Live aim preview  |  Esc close",
            panelLeft + PANEL_WIDTH / 2,
            panelTop + 297,
            0x999999);

        super.drawScreen(mouseX, mouseY, partialTicks);
    }

    private void drawPaintPreviewBar(int x, int y, int width) {
        drawRect(x, y, x + width, y + 22, 0x880B0F16);
        if (!isBlockBrush()) {
            String desc;
            switch (selectedKind) {
                case BrushSnapshot.KIND_SMOOTH:
                    desc = "Smooths terrain height (no block needed)";
                    break;
                case BrushSnapshot.KIND_GRAVITY:
                    desc = "Drops floating sand/gravel/blocks down";
                    break;
                case BrushSnapshot.KIND_EXTINGUISH:
                    desc = "Replaces fire blocks with air in sphere";
                    break;
                case BrushSnapshot.KIND_CLIPBOARD:
                    desc = "Uses your copied schematic / clipboard 3D";
                    break;
                default:
                    desc = "No paint block used";
                    break;
            }
            this.fontRendererObj
                .drawStringWithShadow(this.fontRendererObj.trimStringToWidth(desc, width - 8), x + 5, y + 7, 0xAABBCC);
            return;
        }

        String raw = patternField != null ? patternField.getText()
            .trim() : "";
        if (raw.isEmpty()) {
            raw = "stone";
        }
        List<ResolvedToken> tokens = ClientBlockCatalog.resolveTokens(raw, this.mc);
        if (tokens.isEmpty()) {
            return;
        }
        if (tokens.size() == 1) {
            ResolvedToken tok = tokens.get(0);
            if (tok.stack != null) {
                ClientBlockCatalog.drawBlockIcon(this.mc, tok.stack, x + 3, y + 3);
            }
            int tx = tok.stack != null ? x + 23 : x + 6;
            int col = tok.valid ? 0xFFFFFF : 0xFF6666;
            String label = tok.valid
                ? (tok.percentPrefix + tok.displayName
                    + (tok.blockId >= 0 ? (" (" + ClientBlockCatalog.formatIdMeta(tok.blockId, tok.meta) + ")") : ""))
                : ("Not found: " + tok.raw + " (click Pick)");
            this.fontRendererObj.drawStringWithShadow(
                this.fontRendererObj.trimStringToWidth(label, width - (tx - x) - 4),
                tx,
                y + 7,
                col);
        } else {
            int ix = x + 3;
            int shown = Math.min(5, tokens.size());
            boolean anyBad = false;
            for (int i = 0; i < shown; i++) {
                ResolvedToken tok = tokens.get(i);
                if (!tok.valid) anyBad = true;
                if (tok.stack != null) {
                    ClientBlockCatalog.drawBlockIcon(this.mc, tok.stack, ix, y + 3);
                    ix += 18;
                }
            }
            String txt = tokens.size() + " block mix" + (anyBad ? " \u00a7c(!)" : "");
            this.fontRendererObj.drawStringWithShadow(txt, Math.max(ix + 4, x + 24), y + 7, 0xFFE388);
        }
    }

    private void drawMaskExplanationBar(int x, int y, int width) {
        drawRect(x, y, x + width, y + 22, 0x880B0F16);
        if (selectedKind == BrushSnapshot.KIND_EXTINGUISH) {
            this.fontRendererObj.drawStringWithShadow("Fixed filter: replaces FIRE only", x + 5, y + 7, 0xFFAA66);
            return;
        }
        switch (maskPreset) {
            case MASK_ALL:
                this.fontRendererObj.drawStringWithShadow("Replaces ALL blocks (air + solid)", x + 5, y + 7, 0xDDDDDD);
                return;
            case MASK_AIR_ONLY:
                this.fontRendererObj.drawStringWithShadow("Safe build: fills EMPTY AIR only", x + 5, y + 7, 0x88FF99);
                return;
            case MASK_NON_AIR:
                this.fontRendererObj.drawStringWithShadow("Paint mode: existing blocks only", x + 5, y + 7, 0x7FE3FF);
                return;
            case MASK_CUSTOM:
            default: {
                String eff = effectiveMaskString();
                if (eff.isEmpty()) {
                    this.fontRendererObj
                        .drawStringWithShadow("Type ID/name or click Pick above", x + 5, y + 7, 0xAAAAAA);
                    return;
                }
                List<ResolvedToken> tokens = ClientBlockCatalog.resolveTokens(eff, this.mc);
                if (tokens.isEmpty()) {
                    return;
                }
                ResolvedToken first = tokens.get(0);
                String prefix = maskInvert ? "EXCEPT: " : "ONLY: ";
                int tx = x + 5;
                if (tokens.size() == 1 && first.stack != null) {
                    ClientBlockCatalog.drawBlockIcon(this.mc, first.stack, x + 3, y + 3);
                    tx = x + 23;
                }
                String msg = tokens.size() == 1 ? (prefix + first.displayName
                    + (first.blockId >= 0 ? (" (" + ClientBlockCatalog.formatIdMeta(first.blockId, first.meta) + ")")
                        : ""))
                    : (prefix + tokens.size() + " block types");
                int color = first.valid ? (maskInvert ? 0xFFAAAA : 0x99FFCC) : 0xFF6666;
                this.fontRendererObj.drawStringWithShadow(
                    this.fontRendererObj.trimStringToWidth(msg, width - (tx - x) - 4),
                    tx,
                    y + 7,
                    color);
            }
        }
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }
}
