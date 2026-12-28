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

package com.sk89q.worldedit.session;

import static com.google.common.base.Preconditions.checkNotNull;

import com.sk89q.worldedit.BlockVector;
import com.sk89q.worldedit.Vector;
import com.sk89q.worldedit.blocks.BaseBlock;
import com.sk89q.worldedit.extent.clipboard.BlockArrayClipboard;
import com.sk89q.worldedit.extent.clipboard.Clipboard;
import com.sk89q.worldedit.regions.Region;

/**
 * One session-only entry in a player's wand-copy ({@code //copy}, {@code //cut}, {@code Copy Wand}) clipboard history.
 * Always stores the raw copied clipboard with an identity transform so later preview rotations never mutate it.
 */
public final class ClipboardHistoryEntry {

    private final int id;
    private String name;
    private final ClipboardHolder rawHolder;
    private final int sizeX;
    private final int sizeY;
    private final int sizeZ;
    private final int nonAirCount;
    private final long createdAtMs;
    private final boolean fromCut;
    private boolean pinned;

    public ClipboardHistoryEntry(int id, String name, ClipboardHolder rawHolder, boolean fromCut, long createdAtMs) {
        this.id = id;
        this.name = checkNotNull(name);
        checkNotNull(rawHolder);
        // Always wrap a fresh identity holder so external rotations/flips cannot mutate the saved raw copy.
        this.rawHolder = new ClipboardHolder(rawHolder.getClipboard(), rawHolder.getWorldData());
        Vector dims = rawHolder.getClipboard()
            .getDimensions();
        this.sizeX = Math.max(1, dims.getBlockX());
        this.sizeY = Math.max(1, dims.getBlockY());
        this.sizeZ = Math.max(1, dims.getBlockZ());
        this.nonAirCount = countNonAirBlocks(rawHolder.getClipboard());
        this.fromCut = fromCut;
        this.createdAtMs = createdAtMs;
        this.pinned = false;
    }

    public int getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        String cleaned = name != null ? name.trim() : "";
        if (!cleaned.isEmpty()) {
            this.name = cleaned.length() > 64 ? cleaned.substring(0, 64) : cleaned;
        }
    }

    public ClipboardHolder getRawHolder() {
        return rawHolder;
    }

    /**
     * Returns a fresh {@link ClipboardHolder} with an identity transform wrapping the original copied clipboard.
     */
    public ClipboardHolder newFreshHolder() {
        return new ClipboardHolder(rawHolder.getClipboard(), rawHolder.getWorldData());
    }

    public int getSizeX() {
        return sizeX;
    }

    public int getSizeY() {
        return sizeY;
    }

    public int getSizeZ() {
        return sizeZ;
    }

    public int getNonAirCount() {
        return nonAirCount;
    }

    public long getCreatedAtMs() {
        return createdAtMs;
    }

    public boolean isFromCut() {
        return fromCut;
    }

    public boolean isPinned() {
        return pinned;
    }

    public void setPinned(boolean pinned) {
        this.pinned = pinned;
    }

    public String getDimensionSummary() {
        return sizeX + "x" + sizeY + "x" + sizeZ;
    }

    public static int countNonAirBlocks(Clipboard clipboard) {
        if (clipboard == null) {
            return 0;
        }
        int count = 0;
        if (clipboard instanceof BlockArrayClipboard) {
            BlockArrayClipboard arr = (BlockArrayClipboard) clipboard;
            Vector dims = arr.getDimensions();
            int dx = dims.getBlockX();
            int dy = dims.getBlockY();
            int dz = dims.getBlockZ();
            for (int x = 0; x < dx; x++) {
                for (int y = 0; y < dy; y++) {
                    for (int z = 0; z < dz; z++) {
                        BaseBlock b = arr.getRawBlock(x, y, z);
                        if (b != null && b.getId() != 0) {
                            count++;
                        }
                    }
                }
            }
            return count;
        }
        Region region = clipboard.getRegion();
        for (BlockVector pt : region) {
            if (clipboard.getBlock(pt)
                .getId() != 0) {
                count++;
            }
        }
        return count;
    }
}
