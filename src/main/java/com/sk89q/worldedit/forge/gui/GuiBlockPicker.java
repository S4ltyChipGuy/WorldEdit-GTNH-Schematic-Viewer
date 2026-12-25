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

import java.util.Arrays;
import java.util.List;

import net.minecraft.block.Block;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;

import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

import com.sk89q.worldedit.forge.gui.ClientBlockCatalog.BlockEntry;

/**
 * Searchable visual grid picker showing every registered vanilla and GTNH modded block (and sub-blocks) so players
 * never have to memorize block IDs.
 */
public class GuiBlockPicker extends GuiScreen {

    public interface BlockPickCallback {

        void onPick(String token, boolean appendMix);
    }

    private static final int COLS = 9;
    private static final int ROWS = 5;
    private static final int PAGE_SIZE = COLS * ROWS;
    private static final int SLOT_SIZE = 22;
    private static final int MODAL_WIDTH = 248;
    private static final int MODAL_HEIGHT = 228;

    private static final int BTN_PREV = 1;
    private static final int BTN_NEXT = 2;
    private static final int BTN_MIX = 3;
    private static final int BTN_AIR = 4;
    private static final int BTN_HELD = 5;
    private static final int BTN_BACK = 6;

    private final GuiScreen parent;
    private final String title;
    private final boolean allowAir;
    private final boolean allowMix;
    private final BlockPickCallback callback;

    private int left;
    private int top;
    private int gridLeft;
    private int gridTop;

    private GuiTextField searchField;
    private GuiButton prevBtn;
    private GuiButton nextBtn;
    private GuiButton mixBtn;
    private GuiButton airBtn;
    private GuiButton heldBtn;

    private String lastQuery = "";
    private List<BlockEntry> filtered;
    private int page = 0;
    private boolean mixMode = false;

    public GuiBlockPicker(GuiScreen parent, String title, boolean allowAir, boolean allowMix,
        BlockPickCallback callback) {
        this.parent = parent;
        this.title = title;
        this.allowAir = allowAir;
        this.allowMix = allowMix;
        this.callback = callback;
    }

    @Override
    @SuppressWarnings("unchecked")
    public void initGui() {
        Keyboard.enableRepeatEvents(true);
        this.buttonList.clear();

        left = (this.width - MODAL_WIDTH) / 2;
        top = Math.max(4, (this.height - MODAL_HEIGHT) / 2);
        gridLeft = left + (MODAL_WIDTH - COLS * SLOT_SIZE) / 2;
        gridTop = top + 50;

        String prevText = searchField != null ? searchField.getText() : lastQuery;
        searchField = new GuiTextField(this.fontRendererObj, left + 10, top + 24, MODAL_WIDTH - 20, 17);
        searchField.setMaxStringLength(96);
        searchField.setText(prevText);
        searchField.setFocused(true);

        int navY = gridTop + ROWS * SLOT_SIZE + 5;
        this.buttonList.add(prevBtn = new GuiButton(BTN_PREV, left + 10, navY, 24, 17, "<"));
        this.buttonList.add(nextBtn = new GuiButton(BTN_NEXT, left + MODAL_WIDTH - 34, navY, 24, 17, ">"));

        int bottomY = top + MODAL_HEIGHT - 24;
        int bx = left + 10;
        if (allowMix) {
            this.buttonList.add(mixBtn = new GuiButton(BTN_MIX, bx, bottomY, 64, 18, ""));
            bx += 67;
        }
        if (allowAir) {
            this.buttonList.add(airBtn = new GuiButton(BTN_AIR, bx, bottomY, 44, 18, "Air (0)"));
            bx += 47;
        }
        this.buttonList.add(heldBtn = new GuiButton(BTN_HELD, bx, bottomY, 50, 18, "Held"));
        this.buttonList.add(new GuiButton(BTN_BACK, left + MODAL_WIDTH - 58, bottomY, 48, 18, "Back"));

        refreshFilter(false);
    }

    @Override
    public void onGuiClosed() {
        Keyboard.enableRepeatEvents(false);
        if (searchField != null) {
            lastQuery = searchField.getText();
        }
    }

    @Override
    public void updateScreen() {
        if (searchField != null) {
            searchField.updateCursorCounter();
        }
        updateButtons();
    }

    private void refreshFilter(boolean resetPage) {
        String q = searchField != null ? searchField.getText() : "";
        lastQuery = q;
        filtered = ClientBlockCatalog.search(q);
        if (resetPage) {
            page = 0;
        }
        int totalPages = Math.max(1, (filtered.size() + PAGE_SIZE - 1) / PAGE_SIZE);
        if (page >= totalPages) {
            page = totalPages - 1;
        }
        if (page < 0) {
            page = 0;
        }
        updateButtons();
    }

    private void updateButtons() {
        int totalPages = filtered != null ? Math.max(1, (filtered.size() + PAGE_SIZE - 1) / PAGE_SIZE) : 1;
        if (prevBtn != null) prevBtn.enabled = page > 0;
        if (nextBtn != null) nextBtn.enabled = page + 1 < totalPages;
        if (mixBtn != null) mixBtn.displayString = mixMode ? "\u00a7a+Mix: ON" : "+Mix: OFF";
        if (heldBtn != null) {
            ItemStack held = this.mc != null && this.mc.thePlayer != null ? this.mc.thePlayer.getCurrentEquippedItem()
                : null;
            heldBtn.enabled = held != null && held.getItem() instanceof ItemBlock;
        }
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        switch (button.id) {
            case BTN_PREV:
                if (page > 0) page--;
                break;
            case BTN_NEXT: {
                int totalPages = Math.max(1, (filtered.size() + PAGE_SIZE - 1) / PAGE_SIZE);
                if (page + 1 < totalPages) page++;
                break;
            }
            case BTN_MIX:
                mixMode = !mixMode;
                break;
            case BTN_AIR:
                pickAndMaybeClose("air", mixMode || isShiftKeyDown());
                return;
            case BTN_HELD:
                if (this.mc != null && this.mc.thePlayer != null) {
                    ItemStack held = this.mc.thePlayer.getCurrentEquippedItem();
                    if (held != null && held.getItem() instanceof ItemBlock) {
                        Block b = Block.getBlockFromItem(held.getItem());
                        int id = b != null ? Block.getIdFromBlock(b) : 0;
                        int meta = Math.max(0, held.getItemDamage());
                        if (id > 0) {
                            String tok = meta == 0 ? String.valueOf(id) : (id + ":" + meta);
                            pickAndMaybeClose(tok, mixMode || isShiftKeyDown());
                            return;
                        }
                    }
                }
                break;
            case BTN_BACK:
                this.mc.displayGuiScreen(parent);
                return;
            default:
                break;
        }
        updateButtons();
    }

    private void pickAndMaybeClose(String token, boolean appendMix) {
        callback.onPick(token, appendMix);
        if (!appendMix) {
            this.mc.displayGuiScreen(parent);
        }
    }

    @Override
    public void handleMouseInput() {
        super.handleMouseInput();
        int wheel = Mouse.getEventDWheel();
        if (wheel != 0 && filtered != null) {
            int totalPages = Math.max(1, (filtered.size() + PAGE_SIZE - 1) / PAGE_SIZE);
            if (wheel < 0 && page + 1 < totalPages) {
                page++;
            } else if (wheel > 0 && page > 0) {
                page--;
            }
            updateButtons();
        }
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) {
        super.mouseClicked(mouseX, mouseY, mouseButton);
        if (searchField != null) {
            searchField.mouseClicked(mouseX, mouseY, mouseButton);
        }
        if (mouseButton == 0) {
            BlockEntry hovered = getEntryAt(mouseX, mouseY);
            if (hovered != null) {
                boolean append = allowMix && (mixMode || isShiftKeyDown());
                pickAndMaybeClose(hovered.token, append);
            }
        }
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) {
        if (keyCode == Keyboard.KEY_ESCAPE) {
            this.mc.displayGuiScreen(parent);
            return;
        }
        if (searchField != null && searchField.isFocused()) {
            String before = searchField.getText();
            searchField.textboxKeyTyped(typedChar, keyCode);
            if (!before.equals(searchField.getText())) {
                refreshFilter(true);
            }
            return;
        }
        super.keyTyped(typedChar, keyCode);
    }

    private BlockEntry getEntryAt(int mouseX, int mouseY) {
        if (filtered == null) {
            return null;
        }
        int rx = mouseX - gridLeft;
        int ry = mouseY - gridTop;
        if (rx < 0 || ry < 0 || rx >= COLS * SLOT_SIZE || ry >= ROWS * SLOT_SIZE) {
            return null;
        }
        int col = rx / SLOT_SIZE;
        int row = ry / SLOT_SIZE;
        int idx = page * PAGE_SIZE + row * COLS + col;
        if (idx < 0 || idx >= filtered.size()) {
            return null;
        }
        return filtered.get(idx);
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawRect(0, 0, this.width, this.height, 0x80000000);
        drawRect(left, top, left + MODAL_WIDTH, top + MODAL_HEIGHT, 0xEE12161E);
        drawHorizontalLine(left, left + MODAL_WIDTH - 1, top, 0xFFD99029);
        drawHorizontalLine(left, left + MODAL_WIDTH - 1, top + MODAL_HEIGHT - 1, 0xFFD99029);
        drawVerticalLine(left, top, top + MODAL_HEIGHT - 1, 0xFFD99029);
        drawVerticalLine(left + MODAL_WIDTH - 1, top, top + MODAL_HEIGHT - 1, 0xFFD99029);

        drawCenteredString(this.fontRendererObj, title, left + MODAL_WIDTH / 2, top + 8, 0xFFD37A);
        if (searchField != null) {
            searchField.drawTextBox();
            if (searchField.getText()
                .isEmpty() && !searchField.isFocused()) {
                this.fontRendererObj.drawStringWithShadow("Search name, mod, or ID...", left + 14, top + 29, 0x777777);
            }
        }

        // Draw grid slots
        int startIdx = page * PAGE_SIZE;
        int endIdx = filtered != null ? Math.min(filtered.size(), startIdx + PAGE_SIZE) : 0;
        BlockEntry hovered = null;

        for (int i = 0; i < PAGE_SIZE; i++) {
            int col = i % COLS;
            int row = i / COLS;
            int sx = gridLeft + col * SLOT_SIZE;
            int sy = gridTop + row * SLOT_SIZE;
            drawRect(sx + 1, sy + 1, sx + SLOT_SIZE - 1, sy + SLOT_SIZE - 1, 0x77222A38);

            int idx = startIdx + i;
            if (idx < endIdx) {
                BlockEntry entry = filtered.get(idx);
                boolean isHover = mouseX >= sx && mouseX < sx + SLOT_SIZE && mouseY >= sy && mouseY < sy + SLOT_SIZE;
                if (isHover) {
                    hovered = entry;
                    drawRect(sx + 1, sy + 1, sx + SLOT_SIZE - 1, sy + SLOT_SIZE - 1, 0xAA3A78B8);
                }
                ClientBlockCatalog.drawBlockIcon(this.mc, entry.stack, sx + 3, sy + 3);
            }
        }

        int total = filtered != null ? filtered.size() : 0;
        int totalPages = Math.max(1, (total + PAGE_SIZE - 1) / PAGE_SIZE);
        String countText = total == 0 ? "No matching blocks"
            : String.format("Page %d/%d  (%d blocks)", page + 1, totalPages, total);
        drawCenteredString(
            this.fontRendererObj,
            countText,
            left + MODAL_WIDTH / 2,
            gridTop + ROWS * SLOT_SIZE + 9,
            0xCCCCCC);

        super.drawScreen(mouseX, mouseY, partialTicks);

        if (hovered != null) {
            String hint = allowMix ? "\u00a7eClick: Select  |  Shift+Click: +Mix" : "\u00a7eClick: Select";
            drawHoveringText(
                Arrays.asList(
                    "\u00a7f" + hovered.displayName,
                    "\u00a77" + hovered.registryName,
                    "\u00a7bID: " + hovered.blockId + ":" + hovered.meta,
                    hint),
                mouseX,
                mouseY,
                this.fontRendererObj);
        }
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }
}
