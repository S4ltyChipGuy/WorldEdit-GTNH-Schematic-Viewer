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
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import javax.annotation.Nullable;

import net.minecraft.block.Block;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.entity.RenderItem;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;

import org.lwjgl.opengl.GL11;

import com.sk89q.worldedit.blocks.BlockType;

/**
 * Client-side catalog of all registered vanilla and GTNH modded blocks (with metadata sub-blocks), plus live
 * WorldEdit pattern/mask token resolution and safe 2D icon rendering.
 */
public final class ClientBlockCatalog {

    public static final class BlockEntry {

        public final int blockId;
        public final int meta;
        public final String token;
        public final String registryName;
        public final String modId;
        public final String displayName;
        public final String searchKey;
        public final ItemStack stack;

        BlockEntry(int blockId, int meta, String registryName, String displayName, ItemStack stack) {
            this.blockId = blockId;
            this.meta = meta;
            this.token = meta == 0 ? String.valueOf(blockId) : (blockId + ":" + meta);
            this.registryName = registryName;
            int colon = registryName.indexOf(':');
            this.modId = colon > 0 ? registryName.substring(0, colon) : "minecraft";
            this.displayName = displayName;
            this.stack = stack;
            this.searchKey = (displayName + " " + registryName + " " + blockId + ":" + meta + " " + blockId)
                .toLowerCase(Locale.ROOT);
        }
    }

    public static final class ResolvedToken {

        public final String raw;
        public final boolean valid;
        public final boolean inverted;
        public final boolean specialTag;
        public final String percentPrefix;
        public final int blockId;
        public final int meta;
        public final String displayName;
        @Nullable
        public final ItemStack stack;

        ResolvedToken(String raw, boolean valid, boolean inverted, boolean specialTag, String percentPrefix,
            int blockId, int meta, String displayName, @Nullable ItemStack stack) {
            this.raw = raw;
            this.valid = valid;
            this.inverted = inverted;
            this.specialTag = specialTag;
            this.percentPrefix = percentPrefix;
            this.blockId = blockId;
            this.meta = meta;
            this.displayName = displayName;
            this.stack = stack;
        }
    }

    private static final RenderItem ITEM_RENDERER = new RenderItem();
    private static List<BlockEntry> cachedEntries;

    private ClientBlockCatalog() {}

    public static synchronized List<BlockEntry> getAllBlocks() {
        if (cachedEntries != null) {
            return cachedEntries;
        }
        List<BlockEntry> list = new ArrayList<BlockEntry>(4096);
        Set<Long> seen = new HashSet<Long>();

        for (Object obj : Block.blockRegistry) {
            if (!(obj instanceof Block)) {
                continue;
            }
            Block block = (Block) obj;
            if (block == Blocks.air) {
                continue;
            }
            int blockId = Block.getIdFromBlock(block);
            if (blockId <= 0) {
                continue;
            }
            String regName = String.valueOf(Block.blockRegistry.getNameForObject(block));
            Item item = Item.getItemFromBlock(block);
            if (item == null) {
                continue;
            }

            List<ItemStack> subStacks = new ArrayList<ItemStack>();
            try {
                item.getSubItems(item, null, subStacks);
            } catch (Throwable ignored) {
                subStacks.clear();
            }
            if (subStacks.isEmpty()) {
                subStacks.add(new ItemStack(item, 1, 0));
            }

            for (ItemStack rawStack : subStacks) {
                if (rawStack == null || rawStack.getItem() == null) {
                    continue;
                }
                int meta = Math.max(0, rawStack.getItemDamage());
                long key = (((long) blockId) << 32) | (meta & 0xFFFFFFFFL);
                if (!seen.add(key)) {
                    continue;
                }
                ItemStack safeStack = new ItemStack(item, 1, meta);
                String name = safeDisplayName(block, safeStack, regName);
                list.add(new BlockEntry(blockId, meta, regName, name, safeStack));
            }
        }

        Collections.sort(list, new Comparator<BlockEntry>() {

            @Override
            public int compare(BlockEntry a, BlockEntry b) {
                int idCmp = Integer.compare(a.blockId, b.blockId);
                if (idCmp != 0) {
                    return idCmp;
                }
                return Integer.compare(a.meta, b.meta);
            }
        });
        cachedEntries = Collections.unmodifiableList(list);
        return cachedEntries;
    }

    public static synchronized void invalidateCache() {
        cachedEntries = null;
    }

    public static List<BlockEntry> search(String query) {
        List<BlockEntry> all = getAllBlocks();
        String trimmed = query != null ? query.trim()
            .toLowerCase(Locale.ROOT) : "";
        if (trimmed.isEmpty()) {
            return all;
        }

        // Exact numeric ID match boost so typing "3" shows Dirt (3:0) first!
        int exactId = -1;
        int exactMeta = -1;
        int colon = trimmed.indexOf(':');
        if (colon > 0) {
            try {
                exactId = Integer.parseInt(trimmed.substring(0, colon));
                exactMeta = Integer.parseInt(trimmed.substring(colon + 1));
            } catch (NumberFormatException ignored) {
                exactId = -1;
            }
        } else {
            try {
                exactId = Integer.parseInt(trimmed);
            } catch (NumberFormatException ignored) {
                exactId = -1;
            }
        }

        List<BlockEntry> exact = new ArrayList<BlockEntry>();
        List<BlockEntry> nameMatch = new ArrayList<BlockEntry>();
        List<BlockEntry> other = new ArrayList<BlockEntry>();
        String[] terms = trimmed.split("\\s+");

        for (BlockEntry entry : all) {
            if (exactId > 0 && entry.blockId == exactId && (exactMeta < 0 || entry.meta == exactMeta)) {
                exact.add(entry);
                continue;
            }
            boolean allMatch = true;
            for (String term : terms) {
                if (!entry.searchKey.contains(term)) {
                    allMatch = false;
                    break;
                }
            }
            if (!allMatch) {
                continue;
            }
            if (entry.displayName.toLowerCase(Locale.ROOT)
                .startsWith(trimmed)) {
                nameMatch.add(entry);
            } else {
                other.add(entry);
            }
        }

        List<BlockEntry> result = new ArrayList<BlockEntry>(exact.size() + nameMatch.size() + other.size());
        result.addAll(exact);
        result.addAll(nameMatch);
        result.addAll(other);
        return result;
    }

    public static List<ResolvedToken> resolveTokens(String rawInput, @Nullable Minecraft mc) {
        String trimmed = rawInput != null ? rawInput.trim() : "";
        if (trimmed.isEmpty()) {
            return Collections.emptyList();
        }
        String[] parts = trimmed.split(",");
        List<ResolvedToken> out = new ArrayList<ResolvedToken>(parts.length);
        for (String rawPart : parts) {
            String part = rawPart.trim();
            if (part.isEmpty()) {
                continue;
            }
            out.add(resolveSingle(part, mc));
        }
        return out;
    }

    private static ResolvedToken resolveSingle(String token, @Nullable Minecraft mc) {
        boolean inverted = false;
        String work = token;
        if (work.startsWith("!")) {
            inverted = true;
            work = work.substring(1)
                .trim();
        }

        String percentPrefix = "";
        int pctIdx = work.indexOf('%');
        if (pctIdx > 0) {
            String num = work.substring(0, pctIdx)
                .trim();
            try {
                Double.parseDouble(num);
                percentPrefix = num + "%";
                work = work.substring(pctIdx + 1)
                    .trim();
            } catch (NumberFormatException ignored) {}
        }

        String lower = work.toLowerCase(Locale.ROOT);
        if (lower.isEmpty()) {
            return new ResolvedToken(token, false, inverted, false, percentPrefix, -1, 0, "Empty", null);
        }
        if ("air".equals(lower) || "0".equals(lower) || "0:0".equals(lower) || "minecraft:air".equals(lower)) {
            return new ResolvedToken(token, true, inverted, true, percentPrefix, 0, 0, "Air (0)", null);
        }
        if ("#existing".equals(lower)) {
            return new ResolvedToken(token, true, inverted, true, percentPrefix, -1, 0, "Existing (non-air)", null);
        }
        if ("#solid".equals(lower)) {
            return new ResolvedToken(token, true, inverted, true, percentPrefix, -1, 0, "Solid blocks", null);
        }
        if ("hand".equals(lower)) {
            if (mc != null && mc.thePlayer != null) {
                ItemStack held = mc.thePlayer.getCurrentEquippedItem();
                if (held != null && held.getItem() instanceof ItemBlock) {
                    Block b = Block.getBlockFromItem(held.getItem());
                    int id = b != null ? Block.getIdFromBlock(b) : -1;
                    int meta = Math.max(0, held.getItemDamage());
                    if (b != null && id > 0) {
                        ItemStack copy = new ItemStack(held.getItem(), 1, meta);
                        String name = safeDisplayName(b, copy, String.valueOf(Block.blockRegistry.getNameForObject(b)));
                        return new ResolvedToken(token, true, inverted, false, percentPrefix, id, meta, name, copy);
                    }
                }
            }
            return new ResolvedToken(token, false, inverted, true, percentPrefix, -1, 0, "Hand (not a block)", null);
        }

        // Parse optional :meta suffix
        int meta = 0;
        boolean hasMeta = false;
        String base = work;
        int firstColon = work.indexOf(':');
        int lastColon = work.lastIndexOf(':');
        if (firstColon >= 0) {
            String tail = work.substring(lastColon + 1);
            boolean tailIsNum = isDigits(tail);
            if (tailIsNum && (firstColon == lastColon || lastColon > firstColon)) {
                try {
                    meta = Integer.parseInt(tail);
                    hasMeta = true;
                    base = work.substring(0, lastColon);
                } catch (NumberFormatException ignored) {}
            }
        }

        // 1) Numeric ID (covers 100% of vanilla + GTNH EndlessIDs blocks!)
        if (isDigits(base)) {
            try {
                int id = Integer.parseInt(base);
                Block b = id > 0 ? Block.getBlockById(id) : null;
                if (b != null && b != Blocks.air) {
                    return buildFromBlock(token, inverted, percentPrefix, b, id, meta);
                }
            } catch (NumberFormatException ignored) {}
        }

        // 2) Registry name (minecraft:stone or gregtech:gt.blockcasings1)
        try {
            Block b = Block.getBlockFromName(base);
            if (b != null && b != Blocks.air) {
                int id = Block.getIdFromBlock(b);
                if (id > 0) {
                    return buildFromBlock(token, inverted, percentPrefix, b, id, meta);
                }
            }
        } catch (Throwable ignored) {}

        // 3) Vanilla WorldEdit alias lookup (e.g. "stone", "cobble", "glass", "planks")
        BlockType bt = BlockType.lookup(base, true);
        if (bt != null) {
            int id = bt.getID();
            Block b = id > 0 ? Block.getBlockById(id) : null;
            if (b != null && b != Blocks.air) {
                return buildFromBlock(token, inverted, percentPrefix, b, id, hasMeta ? meta : 0);
            }
        }

        // 4) Other WorldEdit mask tags (e.g. #offset, #region, $biome)
        if (work.startsWith("#") || work.startsWith("$") || work.startsWith(">") || work.startsWith("<")) {
            return new ResolvedToken(token, true, inverted, true, percentPrefix, -1, 0, work, null);
        }

        return new ResolvedToken(token, false, inverted, false, percentPrefix, -1, 0, "Unknown: " + work, null);
    }

    private static ResolvedToken buildFromBlock(String raw, boolean inverted, String percentPrefix, Block block, int id,
        int meta) {
        int safeMeta = Math.max(0, meta);
        Item item = Item.getItemFromBlock(block);
        ItemStack stack = item != null ? new ItemStack(item, 1, safeMeta) : null;
        String reg = String.valueOf(Block.blockRegistry.getNameForObject(block));
        String name = safeDisplayName(block, stack, reg);
        return new ResolvedToken(raw, true, inverted, false, percentPrefix, id, safeMeta, name, stack);
    }

    private static boolean isDigits(String s) {
        if (s == null || s.isEmpty()) {
            return false;
        }
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c < '0' || c > '9') {
                return false;
            }
        }
        return true;
    }

    public static String safeDisplayName(Block block, @Nullable ItemStack stack, String fallback) {
        if (stack != null && stack.getItem() != null) {
            try {
                String n = stack.getDisplayName();
                if (n != null && !n.trim()
                    .isEmpty() && !n.contains(".name")) {
                    return n.trim();
                }
            } catch (Throwable ignored) {}
        }
        try {
            String n = block.getLocalizedName();
            if (n != null && !n.trim()
                .isEmpty() && !n.contains(".name")) {
                return n.trim();
            }
        } catch (Throwable ignored) {}
        int colon = fallback.indexOf(':');
        return colon >= 0 ? fallback.substring(colon + 1) : fallback;
    }

    public static String formatIdMeta(int blockId, int meta) {
        return blockId + ":" + Math.max(0, meta);
    }

    public static void drawBlockIcon(Minecraft mc, @Nullable ItemStack stack, int x, int y) {
        if (mc == null || stack == null || stack.getItem() == null) {
            return;
        }
        try {
            GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_LIGHTING_BIT);
            try {
                RenderHelper.enableGUIStandardItemLighting();
                GL11.glEnable(GL11.GL_DEPTH_TEST);
                GL11.glEnable(GL11.GL_BLEND);
                ITEM_RENDERER.renderItemAndEffectIntoGUI(mc.fontRenderer, mc.getTextureManager(), stack, x, y);
            } finally {
                RenderHelper.disableStandardItemLighting();
                GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
                GL11.glPopAttrib();
            }
        } catch (Throwable ignored) {}
    }
}
