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

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;

import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

import com.sk89q.worldedit.forge.preview.PreviewSnapshot;
import com.sk89q.worldedit.forge.preview.client.ClientClipboardManager;
import com.sk89q.worldedit.forge.preview.client.ClientPreviewManager;
import com.sk89q.worldedit.forge.preview.client.ClientSelectionManager;
import com.sk89q.worldedit.forge.preview.client.ClipboardMiniRenderer;
import com.sk89q.worldedit.forge.preview.net.PacketClipboardHistorySync.EntryMeta;
import com.sk89q.worldedit.session.PreviewSyncHandler;

/**
 * Session-only wand-copy Clipboard History screen with an interactive 3D miniature viewport, 1-click in-world
 * preview, Brush hand-off, Pin/Rename/Delete/Clear controls, and raw-copy {@code .schematic} export with overwrite
 * confirmation.
 */
public class GuiClipboardHistory extends GuiScreen {

    private static final int ROW_HEIGHT = 24;
    private static final int MODAL_SAVE = 1;
    private static final int MODAL_RENAME = 2;

    private static final int BTN_TAB_SCHEMATIC = 1;
    private static final int BTN_TAB_CLIPBOARD = 2;
    private static final int BTN_TAB_SHAPES = 3;
    private static final int BTN_TAB_BRUSH = 4;

    private static final int BTN_COPY_WAND = 10;
    private static final int BTN_SPIN = 11;

    private static final int BTN_PREVIEW_3D = 20;
    private static final int BTN_USE_BRUSH = 21;
    private static final int BTN_SAVE_SCHEM = 22;
    private static final int BTN_RENAME = 23;
    private static final int BTN_PIN = 24;
    private static final int BTN_DELETE = 25;
    private static final int BTN_CLEAR = 26;

    private static final int BTN_INLINE_CONFIRM = 30;
    private static final int BTN_INLINE_CANCEL = 31;

    private final ClipboardMiniRenderer miniRenderer = new ClipboardMiniRenderer();
    private final List<EntryMeta> filtered = new ArrayList<EntryMeta>();

    private int panelLeft;
    private int panelTop;
    private int panelWidth;
    private int panelHeight;
    private int listLeft;
    private int listTop;
    private int listWidth;
    private int listHeight;
    private int viewLeft;
    private int viewTop;
    private int viewWidth;
    private int viewHeight;

    private GuiTextField searchField;
    private GuiTextField inlineField;
    private GuiButton copyWandBtn;
    private GuiButton spinBtn;
    private GuiButton previewBtn;
    private GuiButton brushBtn;
    private GuiButton saveBtn;
    private GuiButton renameBtn;
    private GuiButton pinBtn;
    private GuiButton deleteBtn;
    private GuiButton clearBtn;
    private GuiButton inlineConfirmBtn;
    private GuiButton inlineCancelBtn;

    private int knownHistoryVersion = -1;
    private String lastQuery = "";
    private int selectedEntryId = -1;
    private int scrollOffset = 0;
    private long lastClickTime = 0L;
    private int lastClickedId = -1;

    private int inlineMode = 0; // 0=none, 1=save, 2=rename
    private String armedOverwriteTarget = null;
    private boolean autoSpin = true;
    private long lastFrameTimeNs = 0L;
    private float viewYaw = 35.0F;
    private float viewPitch = 24.0F;
    private float viewZoom = 1.0F;
    private boolean draggingView = false;
    private int lastMouseX;
    private int lastMouseY;

    @Override
    @SuppressWarnings("unchecked")
    public void initGui() {
        Keyboard.enableRepeatEvents(true);
        this.buttonList.clear();

        panelWidth = Math.min(404, this.width - 12);
        panelHeight = Math.min(258, this.height - 12);
        panelLeft = (this.width - panelWidth) / 2;
        panelTop = (this.height - panelHeight) / 2;

        // Top 4-tab bar: [Schematic] | [Clipboard] | [Shapes] | [Brush]
        int tabW = (panelWidth - 28) / 4;
        int tx = panelLeft + 8;
        this.buttonList.add(new GuiButton(BTN_TAB_SCHEMATIC, tx, panelTop + 5, tabW, 16, "Schematic"));
        tx += tabW + 4;
        GuiButton tabClip = new GuiButton(BTN_TAB_CLIPBOARD, tx, panelTop + 5, tabW, 16, "\u00a76Clipboard");
        tabClip.enabled = false;
        this.buttonList.add(tabClip);
        tx += tabW + 4;
        this.buttonList.add(new GuiButton(BTN_TAB_SHAPES, tx, panelTop + 5, tabW, 16, "Shapes"));
        tx += tabW + 4;
        this.buttonList
            .add(new GuiButton(BTN_TAB_BRUSH, tx, panelTop + 5, panelWidth - (tx - panelLeft) - 8, 16, "Brush"));

        // Left column: history list
        listWidth = 174;
        listLeft = panelLeft + 8;
        listTop = panelTop + 48;
        listHeight = panelHeight - 56;

        String prevSearch = searchField != null ? searchField.getText() : lastQuery;
        searchField = new GuiTextField(this.fontRendererObj, listLeft, panelTop + 27, listWidth - 62, 16);
        searchField.setMaxStringLength(64);
        searchField.setText(prevSearch);
        searchField.setFocused(false);
        this.buttonList.add(
            copyWandBtn = new GuiButton(BTN_COPY_WAND, listLeft + listWidth - 58, panelTop + 26, 58, 18, "Copy Wand"));

        // Right column: interactive 3D mini-viewport + metadata + actions
        viewLeft = listLeft + listWidth + 8;
        viewTop = panelTop + 27;
        viewWidth = panelLeft + panelWidth - 8 - viewLeft;
        viewHeight = Math.max(92, panelHeight - 118);

        this.buttonList.add(spinBtn = new GuiButton(BTN_SPIN, viewLeft + viewWidth - 36, viewTop + 3, 33, 14, "Spin"));

        int row1Y = viewTop + viewHeight + 34;
        int w1 = (viewWidth - 8) / 3;
        this.buttonList.add(previewBtn = new GuiButton(BTN_PREVIEW_3D, viewLeft, row1Y, w1, 18, "\u00a7aPreview 3D"));
        this.buttonList
            .add(brushBtn = new GuiButton(BTN_USE_BRUSH, viewLeft + w1 + 4, row1Y, w1, 18, "\u00a7bUse Brush"));
        this.buttonList.add(
            saveBtn = new GuiButton(
                BTN_SAVE_SCHEM,
                viewLeft + (w1 + 4) * 2,
                row1Y,
                viewWidth - (w1 + 4) * 2,
                18,
                "\u00a76Save .schem"));

        int row2Y = row1Y + 21;
        int w2 = (viewWidth - 12) / 4;
        this.buttonList.add(renameBtn = new GuiButton(BTN_RENAME, viewLeft, row2Y, w2, 18, "Rename"));
        this.buttonList.add(pinBtn = new GuiButton(BTN_PIN, viewLeft + w2 + 4, row2Y, w2, 18, "Pin"));
        this.buttonList
            .add(deleteBtn = new GuiButton(BTN_DELETE, viewLeft + (w2 + 4) * 2, row2Y, w2, 18, "\u00a7cDel"));
        this.buttonList.add(
            clearBtn = new GuiButton(BTN_CLEAR, viewLeft + (w2 + 4) * 3, row2Y, viewWidth - (w2 + 4) * 3, 18, "Clear"));

        // Inline Save / Rename overlay controls (hidden unless inlineMode != 0)
        String prevInline = inlineField != null ? inlineField.getText() : "";
        inlineField = new GuiTextField(this.fontRendererObj, viewLeft, row1Y + 12, viewWidth - 110, 16);
        inlineField.setMaxStringLength(64);
        inlineField.setText(prevInline);
        inlineField.setVisible(inlineMode != 0);
        this.buttonList.add(
            inlineConfirmBtn = new GuiButton(
                BTN_INLINE_CONFIRM,
                viewLeft + viewWidth - 106,
                row1Y + 11,
                62,
                18,
                "Save"));
        this.buttonList.add(
            inlineCancelBtn = new GuiButton(BTN_INLINE_CANCEL, viewLeft + viewWidth - 40, row1Y + 11, 40, 18, "Back"));

        knownHistoryVersion = -1;
        lastFrameTimeNs = 0L;
        armedOverwriteTarget = null;
        ClientClipboardManager.getInstance()
            .requestSync();
        ClientPreviewManager.getInstance()
            .requestSchematicList();
        refreshListIfNeeded();
        syncButtons();
    }

    @Override
    public void onGuiClosed() {
        Keyboard.enableRepeatEvents(false);
        miniRenderer.dispose();
        draggingView = false;
    }

    @Override
    public void updateScreen() {
        if (searchField != null) searchField.updateCursorCounter();
        if (inlineField != null) inlineField.updateCursorCounter();
        refreshListIfNeeded();
        syncButtons();
    }

    private void refreshListIfNeeded() {
        ClientClipboardManager mgr = ClientClipboardManager.getInstance();
        String query = searchField != null ? searchField.getText() : "";
        int ver = mgr.getHistoryVersion();
        if (ver == knownHistoryVersion && query.equals(lastQuery)) {
            return;
        }
        knownHistoryVersion = ver;
        lastQuery = query;
        filtered.clear();
        String needle = query.trim()
            .toLowerCase(Locale.ROOT);
        for (EntryMeta e : mgr.getEntries()) {
            if (needle.isEmpty() || e.name.toLowerCase(Locale.ROOT)
                .contains(needle)
                || e.getDimensionSummary()
                    .contains(needle)) {
                filtered.add(e);
            }
        }
        if (getSelectedMeta() == null) {
            selectedEntryId = filtered.isEmpty() ? -1 : filtered.get(0).id;
        }
        clampScroll();
        if (selectedEntryId >= 0) {
            mgr.requestThumbIfNeeded(selectedEntryId);
        }
    }

    private EntryMeta getSelectedMeta() {
        if (selectedEntryId < 0) {
            return null;
        }
        for (EntryMeta e : filtered) {
            if (e.id == selectedEntryId) {
                return e;
            }
        }
        return null;
    }

    private int visibleRows() {
        return Math.max(1, listHeight / ROW_HEIGHT);
    }

    private int maxScroll() {
        return Math.max(0, filtered.size() - visibleRows());
    }

    private void clampScroll() {
        scrollOffset = Math.max(0, Math.min(scrollOffset, maxScroll()));
    }

    private void ensureSelectedVisible() {
        int idx = -1;
        for (int i = 0; i < filtered.size(); i++) {
            if (filtered.get(i).id == selectedEntryId) {
                idx = i;
                break;
            }
        }
        if (idx < 0) {
            clampScroll();
            return;
        }
        if (idx < scrollOffset) {
            scrollOffset = idx;
        } else if (idx >= scrollOffset + visibleRows()) {
            scrollOffset = idx - visibleRows() + 1;
        }
        clampScroll();
    }

    private boolean hasUnpinnedEntries(ClientClipboardManager mgr) {
        for (EntryMeta e : mgr.getEntries()) {
            if (!e.pinned) {
                return true;
            }
        }
        return false;
    }

    private void syncButtons() {
        ClientClipboardManager mgr = ClientClipboardManager.getInstance();
        ClientPreviewManager previewMgr = ClientPreviewManager.getInstance();
        EntryMeta sel = getSelectedMeta();
        boolean hasSel = sel != null;
        boolean inlineOpen = inlineMode != 0;

        copyWandBtn.enabled = previewMgr.hasSelection() || ClientSelectionManager.getInstance()
            .hasDefinedServerSelection();
        spinBtn.displayString = autoSpin ? "\u00a7aSpin" : "Spin";

        previewBtn.visible = !inlineOpen;
        brushBtn.visible = !inlineOpen;
        saveBtn.visible = !inlineOpen;
        renameBtn.visible = !inlineOpen;
        pinBtn.visible = !inlineOpen;
        deleteBtn.visible = !inlineOpen;
        clearBtn.visible = !inlineOpen;

        previewBtn.enabled = hasSel;
        brushBtn.enabled = hasSel;
        saveBtn.enabled = hasSel && mgr.canSaveSchematics();
        renameBtn.enabled = hasSel;
        pinBtn.enabled = hasSel;
        pinBtn.displayString = (hasSel && sel.pinned) ? "\u00a7eUnpin" : "Pin";
        deleteBtn.enabled = hasSel;
        clearBtn.enabled = hasUnpinnedEntries(mgr);

        inlineConfirmBtn.visible = inlineOpen;
        inlineCancelBtn.visible = inlineOpen;
        if (inlineField != null) {
            inlineField.setVisible(inlineOpen);
        }
        if (inlineOpen) {
            String text = inlineField != null ? inlineField.getText()
                .trim() : "";
            boolean valid = !text.isEmpty();
            if (inlineMode == MODAL_SAVE) {
                boolean exists = valid && mgr.schematicExists(text);
                inlineConfirmBtn.displayString = exists ? "\u00a7cOverwrite!" : "\u00a7aSave";
            } else {
                inlineConfirmBtn.displayString = "\u00a7aApply";
            }
            inlineConfirmBtn.enabled = valid;
        }
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        ClientClipboardManager mgr = ClientClipboardManager.getInstance();
        ClientPreviewManager previewMgr = ClientPreviewManager.getInstance();
        EntryMeta sel = getSelectedMeta();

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
            case BTN_TAB_BRUSH:
                previewMgr.openGui(PreviewSyncHandler.GUI_BRUSH);
                return;
            case BTN_COPY_WAND:
                if (previewMgr.hasSelection() || ClientSelectionManager.getInstance()
                    .hasDefinedServerSelection()) {
                    previewMgr.copySelectionAndPreview();
                    previewMgr.openGui(PreviewSyncHandler.GUI_CONTROL);
                }
                return;
            case BTN_SPIN:
                autoSpin = !autoSpin;
                lastFrameTimeNs = System.nanoTime();
                break;
            case BTN_PREVIEW_3D:
                if (sel != null) {
                    mgr.previewInWorld(sel.id);
                    this.mc.displayGuiScreen(null);
                }
                return;
            case BTN_USE_BRUSH:
                if (sel != null) {
                    mgr.useAsBrush(sel.id);
                }
                return;
            case BTN_SAVE_SCHEM:
                if (sel != null) {
                    inlineMode = MODAL_SAVE;
                    armedOverwriteTarget = null;
                    if (inlineField != null) {
                        inlineField.setText(ClientClipboardManager.sanitizeSuggestedName(sel.name));
                        inlineField.setFocused(true);
                    }
                    if (searchField != null) searchField.setFocused(false);
                }
                break;
            case BTN_RENAME:
                if (sel != null) {
                    inlineMode = MODAL_RENAME;
                    armedOverwriteTarget = null;
                    if (inlineField != null) {
                        inlineField.setText(sel.name);
                        inlineField.setFocused(true);
                    }
                    if (searchField != null) searchField.setFocused(false);
                }
                break;
            case BTN_PIN:
                if (sel != null) mgr.togglePin(sel.id);
                break;
            case BTN_DELETE:
                if (sel != null) {
                    mgr.deleteEntry(sel.id);
                    selectedEntryId = -1;
                    armedOverwriteTarget = null;
                }
                break;
            case BTN_CLEAR:
                mgr.clearUnpinned();
                break;
            case BTN_INLINE_CONFIRM:
                submitInline(mgr, sel, false);
                break;
            case BTN_INLINE_CANCEL:
                inlineMode = 0;
                armedOverwriteTarget = null;
                if (inlineField != null) inlineField.setFocused(false);
                break;
            default:
                break;
        }
        syncButtons();
    }

    private void submitInline(ClientClipboardManager mgr, EntryMeta sel, boolean fromEnter) {
        if (sel == null || inlineField == null) {
            inlineMode = 0;
            armedOverwriteTarget = null;
            return;
        }
        String text = inlineField.getText()
            .trim();
        if (text.isEmpty()) {
            return;
        }
        if (inlineMode == MODAL_SAVE) {
            boolean overwrite = mgr.schematicExists(text);
            if (overwrite && fromEnter) {
                String norm = ClientClipboardManager.normalizeSchemName(text);
                if (!norm.equals(armedOverwriteTarget)) {
                    armedOverwriteTarget = norm;
                    return;
                }
            }
            mgr.saveSchematic(sel.id, text, overwrite);
        } else if (inlineMode == MODAL_RENAME) {
            mgr.renameEntry(sel.id, text);
        }
        inlineMode = 0;
        armedOverwriteTarget = null;
        inlineField.setFocused(false);
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) {
        if (inlineMode != 0 && inlineField != null) {
            if (keyCode == Keyboard.KEY_ESCAPE) {
                inlineMode = 0;
                armedOverwriteTarget = null;
                inlineField.setFocused(false);
                syncButtons();
                return;
            }
            if (keyCode == Keyboard.KEY_RETURN || keyCode == Keyboard.KEY_NUMPADENTER) {
                submitInline(ClientClipboardManager.getInstance(), getSelectedMeta(), true);
                syncButtons();
                return;
            }
            String before = inlineField.getText();
            inlineField.textboxKeyTyped(typedChar, keyCode);
            if (!before.equals(inlineField.getText())) {
                armedOverwriteTarget = null;
            }
            syncButtons();
            return;
        }
        if (keyCode == Keyboard.KEY_ESCAPE) {
            this.mc.displayGuiScreen(null);
            return;
        }
        if (searchField != null && searchField.isFocused()) {
            if (keyCode == Keyboard.KEY_DOWN || keyCode == Keyboard.KEY_UP) {
                stepSelection(keyCode == Keyboard.KEY_DOWN ? 1 : -1);
                return;
            }
            searchField.textboxKeyTyped(typedChar, keyCode);
            refreshListIfNeeded();
            syncButtons();
            return;
        }
        if (keyCode == Keyboard.KEY_DOWN) {
            stepSelection(1);
            return;
        }
        if (keyCode == Keyboard.KEY_UP) {
            stepSelection(-1);
            return;
        }
        if (keyCode == Keyboard.KEY_RETURN || keyCode == Keyboard.KEY_NUMPADENTER) {
            EntryMeta sel = getSelectedMeta();
            if (sel != null) {
                ClientClipboardManager.getInstance()
                    .previewInWorld(sel.id);
                this.mc.displayGuiScreen(null);
                return;
            }
        }
        super.keyTyped(typedChar, keyCode);
    }

    private void stepSelection(int delta) {
        if (filtered.isEmpty()) {
            return;
        }
        int curIdx = -1;
        for (int i = 0; i < filtered.size(); i++) {
            if (filtered.get(i).id == selectedEntryId) {
                curIdx = i;
                break;
            }
        }
        int nextIdx = curIdx < 0 ? 0 : Math.max(0, Math.min(filtered.size() - 1, curIdx + delta));
        EntryMeta next = filtered.get(nextIdx);
        selectedEntryId = next.id;
        armedOverwriteTarget = null;
        ensureSelectedVisible();
        ClientClipboardManager.getInstance()
            .requestThumbIfNeeded(next.id);
        syncButtons();
    }

    private boolean isPointInsideButton(GuiButton btn, int mx, int my) {
        return btn != null && btn.visible
            && mx >= btn.xPosition
            && mx < btn.xPosition + btn.width
            && my >= btn.yPosition
            && my < btn.yPosition + btn.height;
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) {
        super.mouseClicked(mouseX, mouseY, mouseButton);
        if (searchField != null) searchField.mouseClicked(mouseX, mouseY, mouseButton);
        if (inlineMode != 0 && inlineField != null) inlineField.mouseClicked(mouseX, mouseY, mouseButton);

        // Inside 3D mini-viewport (ignore clicks on the Spin overlay button)
        if (mouseX >= viewLeft && mouseX < viewLeft + viewWidth
            && mouseY >= viewTop
            && mouseY < viewTop + viewHeight
            && !isPointInsideButton(spinBtn, mouseX, mouseY)) {
            if (mouseButton == 0) {
                draggingView = true;
                lastMouseX = mouseX;
                lastMouseY = mouseY;
                return;
            }
            if (mouseButton == 1) {
                viewYaw = 35.0F;
                viewPitch = 24.0F;
                viewZoom = 1.0F;
                return;
            }
        }

        // Inside history list
        if (mouseButton == 0 && mouseX >= listLeft
            && mouseX < listLeft + listWidth - 5
            && mouseY >= listTop
            && mouseY < listTop + listHeight) {
            int row = (mouseY - listTop) / ROW_HEIGHT;
            int idx = scrollOffset + row;
            if (idx >= 0 && idx < filtered.size()) {
                EntryMeta clicked = filtered.get(idx);
                long now = System.currentTimeMillis();
                if (clicked.id == lastClickedId && (now - lastClickTime) < 350L) {
                    ClientClipboardManager.getInstance()
                        .previewInWorld(clicked.id);
                    this.mc.displayGuiScreen(null);
                    return;
                }
                selectedEntryId = clicked.id;
                lastClickedId = clicked.id;
                lastClickTime = now;
                inlineMode = 0;
                armedOverwriteTarget = null;
                ClientClipboardManager.getInstance()
                    .requestThumbIfNeeded(clicked.id);
                syncButtons();
            }
        }
    }

    @Override
    protected void mouseMovedOrUp(int mouseX, int mouseY, int which) {
        super.mouseMovedOrUp(mouseX, mouseY, which);
        if (which == 0) {
            draggingView = false;
        }
    }

    @Override
    protected void mouseClickMove(int mouseX, int mouseY, int clickedMouseButton, long timeSinceLastClick) {
        super.mouseClickMove(mouseX, mouseY, clickedMouseButton, timeSinceLastClick);
        if (draggingView && clickedMouseButton == 0) {
            int dx = mouseX - lastMouseX;
            int dy = mouseY - lastMouseY;
            lastMouseX = mouseX;
            lastMouseY = mouseY;
            viewYaw += dx * 0.9F;
            viewPitch = Math.max(-80.0F, Math.min(80.0F, viewPitch + dy * 0.8F));
        }
    }

    @Override
    public void handleMouseInput() {
        super.handleMouseInput();
        int wheel = Mouse.getEventDWheel();
        if (wheel == 0) {
            return;
        }
        int mx = Mouse.getEventX() * this.width / this.mc.displayWidth;
        int my = this.height - Mouse.getEventY() * this.height / this.mc.displayHeight - 1;
        if (mx >= viewLeft && mx < viewLeft + viewWidth && my >= viewTop && my < viewTop + viewHeight) {
            viewZoom = Math.max(0.45F, Math.min(4.0F, viewZoom * (wheel > 0 ? 1.15F : 0.87F)));
        } else {
            scrollOffset += wheel > 0 ? -1 : 1;
            clampScroll();
        }
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        refreshListIfNeeded();
        long nowNs = System.nanoTime();
        if (lastFrameTimeNs != 0L && autoSpin && !draggingView) {
            float dt = Math.min(0.1F, Math.max(0.0F, (nowNs - lastFrameTimeNs) / 1_000_000_000.0F));
            viewYaw = (viewYaw + dt * 22.0F) % 360.0F;
        }
        lastFrameTimeNs = nowNs;

        drawRect(panelLeft, panelTop, panelLeft + panelWidth, panelTop + panelHeight, 0xD812161E);
        drawHorizontalLine(panelLeft, panelLeft + panelWidth - 1, panelTop, 0xFFD99029);
        drawHorizontalLine(panelLeft, panelLeft + panelWidth - 1, panelTop + panelHeight - 1, 0xFFD99029);
        drawVerticalLine(panelLeft, panelTop, panelTop + panelHeight - 1, 0xFFD99029);
        drawVerticalLine(panelLeft + panelWidth - 1, panelTop, panelTop + panelHeight - 1, 0xFFD99029);

        if (searchField != null) {
            searchField.drawTextBox();
            if (searchField.getText()
                .isEmpty() && !searchField.isFocused()) {
                this.fontRendererObj
                    .drawString("Search copies...", searchField.xPosition + 4, searchField.yPosition + 4, 0x777777);
            }
        }

        // Left history list
        drawRect(listLeft, listTop, listLeft + listWidth, listTop + listHeight, 0xAA0A0D12);
        ClientClipboardManager mgr = ClientClipboardManager.getInstance();
        if (filtered.isEmpty()) {
            drawCenteredString(
                this.fontRendererObj,
                mgr.getEntries()
                    .isEmpty() ? "No copies yet" : "No matches",
                listLeft + listWidth / 2,
                listTop + listHeight / 2 - 10,
                0x999999);
            drawCenteredString(
                this.fontRendererObj,
                "Use //copy, //cut, or",
                listLeft + listWidth / 2,
                listTop + listHeight / 2 + 2,
                0x778899);
            drawCenteredString(
                this.fontRendererObj,
                "Copy Wand to add",
                listLeft + listWidth / 2,
                listTop + listHeight / 2 + 12,
                0x778899);
        } else {
            int visible = visibleRows();
            int activeId = mgr.getActiveId();
            for (int row = 0; row < visible; row++) {
                int idx = scrollOffset + row;
                if (idx >= filtered.size()) break;
                EntryMeta e = filtered.get(idx);
                int ry = listTop + row * ROW_HEIGHT;
                boolean selected = (e.id == selectedEntryId);
                boolean hovered = mouseX >= listLeft && mouseX < listLeft + listWidth - 5
                    && mouseY >= ry
                    && mouseY < ry + ROW_HEIGHT;
                if (selected) {
                    drawRect(listLeft + 1, ry + 1, listLeft + listWidth - 6, ry + ROW_HEIGHT - 1, 0xCC225577);
                } else if (hovered) {
                    drawRect(listLeft + 1, ry + 1, listLeft + listWidth - 6, ry + ROW_HEIGHT - 1, 0x66334455);
                }
                String prefix = (e.pinned ? "\u00a7e\u2605 " : "") + (e.id == activeId ? "\u00a7a\u25cf " : "");
                this.fontRendererObj.drawStringWithShadow(
                    this.fontRendererObj.trimStringToWidth(prefix + e.name, listWidth - 14),
                    listLeft + 4,
                    ry + 3,
                    selected ? 0xFFFFFF : 0xDDDDDD);
                String meta = (e.fromCut ? "\u00a7cCut" : "\u00a7bCopy") + "\u00a77 "
                    + e.getDimensionSummary()
                    + " | "
                    + formatCount(e.nonAirCount);
                this.fontRendererObj.drawStringWithShadow(
                    this.fontRendererObj.trimStringToWidth(meta, listWidth - 14),
                    listLeft + 4,
                    ry + 13,
                    0x99AABB);
            }
            if (maxScroll() > 0) {
                int trackX = listLeft + listWidth - 4;
                drawRect(trackX, listTop + 1, trackX + 3, listTop + listHeight - 1, 0x66000000);
                int thumbH = Math.max(14, (listHeight * visible) / filtered.size());
                int thumbY = listTop + 1 + ((listHeight - 2 - thumbH) * scrollOffset) / maxScroll();
                drawRect(trackX, thumbY, trackX + 3, thumbY + thumbH, 0xFFD99029);
            }
        }

        // Right 3D mini-viewport box
        drawRect(viewLeft, viewTop, viewLeft + viewWidth, viewTop + viewHeight, 0xCC090C11);
        drawHorizontalLine(viewLeft, viewLeft + viewWidth - 1, viewTop, 0xFF3A8FB7);
        drawHorizontalLine(viewLeft, viewLeft + viewWidth - 1, viewTop + viewHeight - 1, 0xFF3A8FB7);
        drawVerticalLine(viewLeft, viewTop, viewTop + viewHeight - 1, 0xFF3A8FB7);
        drawVerticalLine(viewLeft + viewWidth - 1, viewTop, viewTop + viewHeight - 1, 0xFF3A8FB7);

        EntryMeta sel = getSelectedMeta();
        if (sel != null) {
            PreviewSnapshot thumb = mgr.getThumbnail(sel.id);
            if (thumb != null && thumb.isBlocksIncluded()) {
                if (thumb.getNonAirBlockCount() == 0) {
                    drawCenteredString(
                        this.fontRendererObj,
                        "Empty (all air)",
                        viewLeft + viewWidth / 2,
                        viewTop + viewHeight / 2 - 4,
                        0x99AABB);
                } else {
                    miniRenderer.render(
                        this.mc,
                        thumb,
                        viewLeft + 1,
                        viewTop + 1,
                        viewWidth - 2,
                        viewHeight - 2,
                        viewYaw,
                        viewPitch,
                        viewZoom);
                }
            } else {
                drawCenteredString(
                    this.fontRendererObj,
                    "Loading 3D preview...",
                    viewLeft + viewWidth / 2,
                    viewTop + viewHeight / 2 - 4,
                    0x7FE3FF);
            }
            this.fontRendererObj
                .drawStringWithShadow("Drag: orbit  Scroll: zoom", viewLeft + 4, viewTop + viewHeight - 10, 0x8899AA);
        } else {
            drawCenteredString(
                this.fontRendererObj,
                "Select a wand copy to preview",
                viewLeft + viewWidth / 2,
                viewTop + viewHeight / 2 - 4,
                0x888888);
        }

        // Metadata readout strip
        int metaY = viewTop + viewHeight + 4;
        drawRect(viewLeft, metaY, viewLeft + viewWidth, metaY + 26, 0x880A0D12);
        if (sel != null) {
            this.fontRendererObj.drawStringWithShadow(
                this.fontRendererObj.trimStringToWidth(sel.name, viewWidth - 8),
                viewLeft + 4,
                metaY + 4,
                0xFFFFFF);
            String info = (sel.fromCut ? "Cut" : "Copy") + " | "
                + sel.getDimensionSummary()
                + " | "
                + formatCount(sel.nonAirCount)
                + " blks | "
                + formatAge(sel.createdAtMs);
            this.fontRendererObj.drawStringWithShadow(
                this.fontRendererObj.trimStringToWidth(info, viewWidth - 8),
                viewLeft + 4,
                metaY + 14,
                0x88E5CC);
        } else {
            this.fontRendererObj
                .drawStringWithShadow("Session-only history (clears on exit)", viewLeft + 4, metaY + 9, 0xAAAAAA);
        }

        // Inline Save / Rename label
        if (inlineMode != 0) {
            int labelY = viewTop + viewHeight + 34;
            if (inlineMode == MODAL_SAVE) {
                String txt = inlineField != null ? inlineField.getText()
                    .trim() : "";
                boolean exists = !txt.isEmpty() && mgr.schematicExists(txt);
                String lbl = exists ? "\u00a7cFile exists! Press Enter again or click Overwrite!"
                    : "Save raw copy as .schematic:";
                this.fontRendererObj.drawStringWithShadow(
                    this.fontRendererObj.trimStringToWidth(lbl, viewWidth),
                    viewLeft,
                    labelY,
                    exists ? 0xFF8866 : 0xFFD37A);
            } else {
                this.fontRendererObj.drawStringWithShadow("Rename history entry:", viewLeft, labelY, 0x7FE3FF);
            }
            if (inlineField != null) {
                inlineField.drawTextBox();
            }
        }

        super.drawScreen(mouseX, mouseY, partialTicks);
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }

    private static String formatCount(int blocks) {
        if (blocks >= 1_000_000) return String.format(Locale.ROOT, "%.1fM", blocks / 1_000_000.0D);
        if (blocks >= 1_000) return String.format(Locale.ROOT, "%.1fk", blocks / 1_000.0D);
        return String.valueOf(blocks);
    }

    private static String formatAge(long createdAtMs) {
        long sec = Math.max(0L, (System.currentTimeMillis() - createdAtMs) / 1000L);
        if (sec < 60L) return "just now";
        if (sec < 3600L) return (sec / 60L) + "m ago";
        return (sec / 3600L) + "h ago";
    }
}
