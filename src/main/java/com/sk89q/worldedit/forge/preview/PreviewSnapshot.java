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

package com.sk89q.worldedit.forge.preview;

import static com.google.common.base.Preconditions.checkNotNull;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;

import javax.annotation.Nullable;

import com.sk89q.worldedit.BlockVector;
import com.sk89q.worldedit.Vector;
import com.sk89q.worldedit.blocks.BaseBlock;
import com.sk89q.worldedit.extent.clipboard.BlockArrayClipboard;
import com.sk89q.worldedit.extent.clipboard.Clipboard;
import com.sk89q.worldedit.extent.transform.BlockTransformExtent;
import com.sk89q.worldedit.extent.transform.BlockTransformHook;
import com.sk89q.worldedit.math.transform.AffineTransform;
import com.sk89q.worldedit.math.transform.Transform;
import com.sk89q.worldedit.regions.Region;
import com.sk89q.worldedit.session.ClipboardHolder;
import com.sk89q.worldedit.session.SchematicPreviewState;
import com.sk89q.worldedit.world.registry.BlockRegistry;
import com.sk89q.worldedit.world.registry.WorldData;

/**
 * Immutable paletted snapshot of a transformed clipboard for fast client preview rendering and network transfer.
 *
 * <p>
 * Safe to construct on background threads and on dedicated servers (no client or OpenGL imports).
 * </p>
 */
public final class PreviewSnapshot {

    public static final long SPARSE_VOLUME_THRESHOLD = 2_000_000L;
    public static final long MAX_SPARSE_VOLUME = 1_000_000_000L;
    public static final int MAX_SPARSE_NON_EMPTY_SECTIONS = 32_768;
    public static final int SECTION_VOLUME = 4096;

    private final String name;
    private final String transformSummary;
    private final int revision;
    private final int dimensionId;
    private final int minRelX;
    private final int minRelY;
    private final int minRelZ;
    private final int sizeX;
    private final int sizeY;
    private final int sizeZ;
    private final int anchorX;
    private final int anchorY;
    private final int anchorZ;
    private final int nonAirBlockCount;
    private final boolean blocksIncluded;
    private final int[] paletteBlockIds;
    private final int[] paletteBlockData;
    @Nullable
    private final short[] shortIndices;
    @Nullable
    private final int[] intIndices;
    private final boolean sparse;
    private final int secX;
    private final int secY;
    private final int secZ;
    @Nullable
    private final short[][] sparseShortSections;
    @Nullable
    private final int[][] sparseIntSections;
    private final int nonEmptySectionCount;

    PreviewSnapshot(String name, String transformSummary, int revision, int dimensionId, int minRelX, int minRelY,
        int minRelZ, int sizeX, int sizeY, int sizeZ, int anchorX, int anchorY, int anchorZ, int nonAirBlockCount,
        boolean blocksIncluded, int[] paletteBlockIds, int[] paletteBlockData, @Nullable short[] shortIndices,
        @Nullable int[] intIndices) {
        this(
            name,
            transformSummary,
            revision,
            dimensionId,
            minRelX,
            minRelY,
            minRelZ,
            sizeX,
            sizeY,
            sizeZ,
            anchorX,
            anchorY,
            anchorZ,
            nonAirBlockCount,
            blocksIncluded,
            paletteBlockIds,
            paletteBlockData,
            shortIndices,
            intIndices,
            false,
            (Math.max(1, sizeX) + 15) >> 4,
            (Math.max(1, sizeY) + 15) >> 4,
            (Math.max(1, sizeZ) + 15) >> 4,
            null,
            null,
            0);
    }

    PreviewSnapshot(String name, String transformSummary, int revision, int dimensionId, int minRelX, int minRelY,
        int minRelZ, int sizeX, int sizeY, int sizeZ, int anchorX, int anchorY, int anchorZ, int nonAirBlockCount,
        boolean blocksIncluded, int[] paletteBlockIds, int[] paletteBlockData, @Nullable short[] shortIndices,
        @Nullable int[] intIndices, boolean sparse, int secX, int secY, int secZ,
        @Nullable short[][] sparseShortSections, @Nullable int[][] sparseIntSections, int nonEmptySectionCount) {
        this.name = checkNotNull(name);
        this.transformSummary = checkNotNull(transformSummary);
        this.revision = revision;
        this.dimensionId = dimensionId;
        this.minRelX = minRelX;
        this.minRelY = minRelY;
        this.minRelZ = minRelZ;
        this.sizeX = sizeX;
        this.sizeY = sizeY;
        this.sizeZ = sizeZ;
        this.anchorX = anchorX;
        this.anchorY = anchorY;
        this.anchorZ = anchorZ;
        this.nonAirBlockCount = nonAirBlockCount;
        this.blocksIncluded = blocksIncluded;
        this.paletteBlockIds = checkNotNull(paletteBlockIds);
        this.paletteBlockData = checkNotNull(paletteBlockData);
        this.shortIndices = shortIndices;
        this.intIndices = intIndices;
        this.sparse = sparse;
        this.secX = secX;
        this.secY = secY;
        this.secZ = secZ;
        this.sparseShortSections = sparseShortSections;
        this.sparseIntSections = sparseIntSections;
        this.nonEmptySectionCount = nonEmptySectionCount;
    }

    public String getName() {
        return name;
    }

    public String getTransformSummary() {
        return transformSummary;
    }

    public int getRevision() {
        return revision;
    }

    public int getDimensionId() {
        return dimensionId;
    }

    public int getMinRelX() {
        return minRelX;
    }

    public int getMinRelY() {
        return minRelY;
    }

    public int getMinRelZ() {
        return minRelZ;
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

    public int getAnchorX() {
        return anchorX;
    }

    public int getAnchorY() {
        return anchorY;
    }

    public int getAnchorZ() {
        return anchorZ;
    }

    public int getWorldMinX() {
        return anchorX + minRelX;
    }

    public int getWorldMinY() {
        return anchorY + minRelY;
    }

    public int getWorldMinZ() {
        return anchorZ + minRelZ;
    }

    public int getNonAirBlockCount() {
        return nonAirBlockCount;
    }

    public boolean isBlocksIncluded() {
        return blocksIncluded;
    }

    public boolean isSparse() {
        return sparse;
    }

    public int getSectionCountX() {
        return secX;
    }

    public int getSectionCountY() {
        return secY;
    }

    public int getSectionCountZ() {
        return secZ;
    }

    public int getNonEmptySectionCount() {
        return nonEmptySectionCount;
    }

    public boolean hasNonEmptySection(int sxi, int syi, int szi) {
        if (!blocksIncluded || sxi < 0 || syi < 0 || szi < 0 || sxi >= secX || syi >= secY || szi >= secZ) {
            return false;
        }
        if (!sparse) {
            return true;
        }
        int secIdx = (syi * secZ + szi) * secX + sxi;
        if (sparseShortSections != null) {
            return sparseShortSections[secIdx] != null;
        }
        if (sparseIntSections != null) {
            return sparseIntSections[secIdx] != null;
        }
        return false;
    }

    @Nullable
    short[][] getSparseShortSections() {
        return sparseShortSections;
    }

    @Nullable
    int[][] getSparseIntSections() {
        return sparseIntSections;
    }

    public int getPaletteSize() {
        return paletteBlockIds.length;
    }

    public int getPaletteBlockId(int paletteIndex) {
        return paletteBlockIds[paletteIndex];
    }

    public int getPaletteBlockData(int paletteIndex) {
        return paletteBlockData[paletteIndex];
    }

    public long getVolume() {
        return (long) sizeX * (long) sizeY * (long) sizeZ;
    }

    public int indexOf(int lx, int ly, int lz) {
        return (ly * sizeZ + lz) * sizeX + lx;
    }

    public int getPaletteIndex(int lx, int ly, int lz) {
        if (!blocksIncluded || lx < 0 || ly < 0 || lz < 0 || lx >= sizeX || ly >= sizeY || lz >= sizeZ) {
            return 0;
        }
        if (sparse) {
            int secIdx = ((ly >> 4) * secZ + (lz >> 4)) * secX + (lx >> 4);
            int inSec = ((ly & 15) << 8) | ((lz & 15) << 4) | (lx & 15);
            if (sparseShortSections != null) {
                short[] sec = sparseShortSections[secIdx];
                return sec != null ? (sec[inSec] & 0xFFFF) : 0;
            }
            if (sparseIntSections != null) {
                int[] sec = sparseIntSections[secIdx];
                return sec != null ? sec[inSec] : 0;
            }
            return 0;
        }
        int idx = indexOf(lx, ly, lz);
        if (shortIndices != null) {
            return shortIndices[idx] & 0xFFFF;
        }
        if (intIndices != null) {
            return intIndices[idx];
        }
        return 0;
    }

    public int getTotalVolumeInt() {
        return sizeX * sizeY * sizeZ;
    }

    public int getPaletteIndexLinear(int linearIndex) {
        if (!blocksIncluded) {
            return 0;
        }
        if (sparse) {
            int plane = sizeX * sizeZ;
            int ly = linearIndex / plane;
            int rem = linearIndex - ly * plane;
            int lz = rem / sizeX;
            int lx = rem - lz * sizeX;
            return getPaletteIndex(lx, ly, lz);
        }
        if (shortIndices != null) {
            return shortIndices[linearIndex] & 0xFFFF;
        }
        if (intIndices != null) {
            return intIndices[linearIndex];
        }
        return 0;
    }

    public int getBlockId(int lx, int ly, int lz) {
        return paletteBlockIds[getPaletteIndex(lx, ly, lz)];
    }

    public int getBlockData(int lx, int ly, int lz) {
        return paletteBlockData[getPaletteIndex(lx, ly, lz)];
    }

    public PreviewSnapshot withAnchor(int newAnchorX, int newAnchorY, int newAnchorZ, int newDimensionId) {
        return new PreviewSnapshot(
            name,
            transformSummary,
            revision,
            newDimensionId,
            minRelX,
            minRelY,
            minRelZ,
            sizeX,
            sizeY,
            sizeZ,
            newAnchorX,
            newAnchorY,
            newAnchorZ,
            nonAirBlockCount,
            blocksIncluded,
            paletteBlockIds,
            paletteBlockData,
            shortIndices,
            intIndices,
            sparse,
            secX,
            secY,
            secZ,
            sparseShortSections,
            sparseIntSections,
            nonEmptySectionCount);
    }

    /**
     * Bakes the clipboard and its current transform into a paletted snapshot anchored at {@code anchor}.
     */
    public static PreviewSnapshot fromClipboard(ClipboardHolder holder, WorldData worldData, String name, Vector anchor,
        int revision, int dimensionId, int maxBlocks) {
        return fromClipboard(holder, worldData, name, anchor, revision, dimensionId, maxBlocks, null);
    }

    /**
     * Bakes the clipboard and its current transform into a paletted snapshot anchored at {@code anchor}.
     * Returns {@code null} if {@code cancelled} returns {@code true} during construction.
     */
    @Nullable
    public static PreviewSnapshot fromClipboard(ClipboardHolder holder, WorldData worldData, String name, Vector anchor,
        int revision, int dimensionId, int maxBlocks, @Nullable BooleanSupplier cancelled) {
        checkNotNull(holder);
        checkNotNull(worldData);
        checkNotNull(anchor);

        Clipboard clipboard = holder.getClipboard();
        Transform transform = holder.getTransform();
        Region region = clipboard.getRegion();
        Vector origin = clipboard.getOrigin();
        Vector min = region.getMinimumPoint();
        Vector max = region.getMaximumPoint();

        Vector[] corners = new Vector[] { new Vector(min.getX(), min.getY(), min.getZ()),
            new Vector(max.getX(), min.getY(), min.getZ()), new Vector(min.getX(), max.getY(), min.getZ()),
            new Vector(min.getX(), min.getY(), max.getZ()), new Vector(max.getX(), max.getY(), min.getZ()),
            new Vector(max.getX(), min.getY(), max.getZ()), new Vector(min.getX(), max.getY(), max.getZ()),
            new Vector(max.getX(), max.getY(), max.getZ()) };

        int minRelX = Integer.MAX_VALUE;
        int minRelY = Integer.MAX_VALUE;
        int minRelZ = Integer.MAX_VALUE;
        int maxRelX = Integer.MIN_VALUE;
        int maxRelY = Integer.MIN_VALUE;
        int maxRelZ = Integer.MIN_VALUE;

        for (Vector corner : corners) {
            Vector rel = transform.apply(corner.subtract(origin));
            int rx = rel.getBlockX();
            int ry = rel.getBlockY();
            int rz = rel.getBlockZ();
            if (rx < minRelX) minRelX = rx;
            if (ry < minRelY) minRelY = ry;
            if (rz < minRelZ) minRelZ = rz;
            if (rx > maxRelX) maxRelX = rx;
            if (ry > maxRelY) maxRelY = ry;
            if (rz > maxRelZ) maxRelZ = rz;
        }

        int sizeX = Math.max(1, maxRelX - minRelX + 1);
        int sizeY = Math.max(1, maxRelY - minRelY + 1);
        int sizeZ = Math.max(1, maxRelZ - minRelZ + 1);

        String resolvedName = name != null && !name.isEmpty() ? name : "Clipboard";
        String summary = SchematicPreviewState.summarizeTransform(transform);
        int ax = anchor.getBlockX();
        int ay = anchor.getBlockY();
        int az = anchor.getBlockZ();

        long areaXZ = (long) sizeX * (long) sizeZ;
        long volume = (areaXZ > MAX_SPARSE_VOLUME || sizeY > MAX_SPARSE_VOLUME / Math.max(1L, areaXZ)) ? Long.MAX_VALUE
            : areaXZ * (long) sizeY;
        boolean fitsVolume = volume <= MAX_SPARSE_VOLUME;

        if (!fitsVolume) {
            return wireframeOnly(
                resolvedName,
                summary,
                revision,
                dimensionId,
                minRelX,
                minRelY,
                minRelZ,
                sizeX,
                sizeY,
                sizeZ,
                ax,
                ay,
                az,
                0);
        }

        boolean useSparse = volume > SPARSE_VOLUME_THRESHOLD || volume > Integer.MAX_VALUE;
        int totalDense = useSparse ? 0 : (int) volume;
        int secX = (sizeX + 15) >> 4;
        int secY = (sizeY + 15) >> 4;
        int secZ = (sizeZ + 15) >> 4;
        boolean identity = transform.isIdentity();
        boolean isAffine = !identity && (transform instanceof AffineTransform);
        BlockRegistry registry = worldData.getBlockRegistry();
        BlockTransformHook hook = worldData.getBlockTransformHook();

        PaletteBuilder palette = new PaletteBuilder(
            useSparse,
            totalDense,
            sizeX,
            sizeZ,
            secX,
            secY,
            secZ,
            maxBlocks,
            identity,
            transform,
            registry,
            hook);

        boolean overflowed = false;
        if (clipboard instanceof BlockArrayClipboard) {
            BlockArrayClipboard arrayClipboard = (BlockArrayClipboard) clipboard;
            int minX = min.getBlockX();
            int minY = min.getBlockY();
            int minZ = min.getBlockZ();
            int dimX = max.getBlockX() - minX + 1;
            int dimY = max.getBlockY() - minY + 1;
            int dimZ = max.getBlockZ() - minZ + 1;
            double originX = origin.getX();
            double originY = origin.getY();
            double originZ = origin.getZ();

            double m00 = 0, m01 = 0, m02 = 0, m03 = 0;
            double m10 = 0, m11 = 0, m12 = 0, m13 = 0;
            double m20 = 0, m21 = 0, m22 = 0, m23 = 0;
            if (isAffine) {
                double[] c = ((AffineTransform) transform).coefficients();
                m00 = c[0];
                m01 = c[1];
                m02 = c[2];
                m03 = c[3];
                m10 = c[4];
                m11 = c[5];
                m12 = c[6];
                m13 = c[7];
                m20 = c[8];
                m21 = c[9];
                m22 = c[10];
                m23 = c[11];
            }

            outer: for (int x = 0; x < dimX; x++) {
                if (cancelled != null && cancelled.getAsBoolean()) {
                    return null;
                }
                double dx = (minX + x) - originX;
                int idLx = identity ? ((int) Math.round(dx) - minRelX) : 0;
                if (identity && (idLx < 0 || idLx >= sizeX)) {
                    continue;
                }

                for (int y = 0; y < dimY; y++) {
                    double dy = (minY + y) - originY;
                    int idLy = identity ? ((int) Math.round(dy) - minRelY) : 0;
                    if (identity && (idLy < 0 || idLy >= sizeY)) {
                        continue;
                    }

                    double bx = 0, by = 0, bz = 0;
                    if (isAffine) {
                        bx = dx * m00 + dy * m01 + m03;
                        by = dx * m10 + dy * m11 + m13;
                        bz = dx * m20 + dy * m21 + m23;
                    }

                    for (int z = 0; z < dimZ; z++) {
                        BaseBlock raw = arrayClipboard.getRawBlock(x, y, z);
                        if (raw == null || raw.getId() == 0) {
                            continue;
                        }
                        int pIdx = palette.resolve(raw);
                        if (pIdx == 0) {
                            continue;
                        }

                        int lx, ly, lz;
                        if (identity) {
                            lx = idLx;
                            ly = idLy;
                            lz = (int) Math.round((minZ + z) - originZ) - minRelZ;
                            if (lz < 0 || lz >= sizeZ) {
                                continue;
                            }
                        } else if (isAffine) {
                            double dz = (minZ + z) - originZ;
                            lx = (int) Math.round(bx + dz * m02) - minRelX;
                            ly = (int) Math.round(by + dz * m12) - minRelY;
                            lz = (int) Math.round(bz + dz * m22) - minRelZ;
                            if (lx < 0 || ly < 0 || lz < 0 || lx >= sizeX || ly >= sizeY || lz >= sizeZ) {
                                continue;
                            }
                        } else {
                            Vector rel = transform.apply(new Vector(dx, dy, (minZ + z) - originZ));
                            lx = rel.getBlockX() - minRelX;
                            ly = rel.getBlockY() - minRelY;
                            lz = rel.getBlockZ() - minRelZ;
                            if (lx < 0 || ly < 0 || lz < 0 || lx >= sizeX || ly >= sizeY || lz >= sizeZ) {
                                continue;
                            }
                        }
                        if (!palette.put(lx, ly, lz, pIdx)) {
                            overflowed = true;
                            break outer;
                        }
                    }
                }
            }
        } else {
            int seen = 0;
            for (BlockVector pt : region) {
                if (cancelled != null && (seen++ & 0xFFF) == 0 && cancelled.getAsBoolean()) {
                    return null;
                }
                BaseBlock raw = clipboard.getBlock(pt);
                if (raw.getId() == 0) {
                    continue;
                }
                int pIdx = palette.resolve(raw);
                if (pIdx == 0) {
                    continue;
                }

                Vector rel = identity ? pt.subtract(origin) : transform.apply(pt.subtract(origin));
                int lx = rel.getBlockX() - minRelX;
                int ly = rel.getBlockY() - minRelY;
                int lz = rel.getBlockZ() - minRelZ;
                if (lx < 0 || ly < 0 || lz < 0 || lx >= sizeX || ly >= sizeY || lz >= sizeZ) {
                    continue;
                }
                if (!palette.put(lx, ly, lz, pIdx)) {
                    overflowed = true;
                    break;
                }
            }
        }

        if (overflowed) {
            return wireframeOnly(
                resolvedName,
                summary,
                revision,
                dimensionId,
                minRelX,
                minRelY,
                minRelZ,
                sizeX,
                sizeY,
                sizeZ,
                ax,
                ay,
                az,
                palette.nonAir);
        }

        int palSize = palette.palIds.size();
        int[] finalIds = new int[palSize];
        int[] finalData = new int[palSize];
        for (int i = 0; i < palSize; i++) {
            finalIds[i] = palette.palIds.get(i);
            finalData[i] = palette.palData.get(i);
        }

        return new PreviewSnapshot(
            resolvedName,
            summary,
            revision,
            dimensionId,
            minRelX,
            minRelY,
            minRelZ,
            sizeX,
            sizeY,
            sizeZ,
            ax,
            ay,
            az,
            palette.nonAir,
            true,
            finalIds,
            finalData,
            palette.shortIdx,
            palette.intIdx,
            useSparse,
            secX,
            secY,
            secZ,
            palette.sparseShort,
            palette.sparseInt,
            palette.nonEmptySections);
    }

    public static final int THUMBNAIL_MAX_DIM = 48;

    /**
     * Builds a compact 3D preview snapshot suitable for the interactive miniature viewport in the Clipboard History
     * GUI. Copies up to {@code 48x48x48} are kept exact (1:1); larger copies are downsampled so every output cell
     * picks the first non-air block inside its stride cube. Always uses the raw identity transform.
     */
    public static PreviewSnapshot fromClipboardThumbnail(ClipboardHolder holder, WorldData worldData, String name,
        int entryId) {
        checkNotNull(holder);
        checkNotNull(worldData);
        Clipboard clipboard = holder.getClipboard();
        Region region = clipboard.getRegion();
        Vector min = region.getMinimumPoint();
        Vector max = region.getMaximumPoint();
        int minX = min.getBlockX();
        int minY = min.getBlockY();
        int minZ = min.getBlockZ();
        int dimX = Math.max(1, max.getBlockX() - minX + 1);
        int dimY = Math.max(1, max.getBlockY() - minY + 1);
        int dimZ = Math.max(1, max.getBlockZ() - minZ + 1);
        int maxDim = Math.max(dimX, Math.max(dimY, dimZ));
        long vol = (long) dimX * (long) dimY * (long) dimZ;

        ClipboardHolder rawHolder = new ClipboardHolder(clipboard, worldData);
        if (maxDim <= THUMBNAIL_MAX_DIM && vol <= 110_592L) {
            return fromClipboard(rawHolder, worldData, name, Vector.ZERO, entryId, 0, 131_072);
        }

        int step = Math.max(2, (maxDim + THUMBNAIL_MAX_DIM - 1) / THUMBNAIL_MAX_DIM);
        int txDim = Math.max(1, (dimX + step - 1) / step);
        int tyDim = Math.max(1, (dimY + step - 1) / step);
        int tzDim = Math.max(1, (dimZ + step - 1) / step);
        int total = txDim * tyDim * tzDim;
        short[] shortIdx = new short[total];
        List<Integer> palIds = new ArrayList<Integer>();
        List<Integer> palData = new ArrayList<Integer>();
        Map<Long, Integer> palMap = new HashMap<Long, Integer>();
        palIds.add(0);
        palData.add(0);
        palMap.put(0L, 0);
        int nonAir = 0;

        BlockArrayClipboard arr = (clipboard instanceof BlockArrayClipboard) ? (BlockArrayClipboard) clipboard : null;
        for (int ty = 0; ty < tyDim; ty++) {
            int y0 = ty * step;
            int y1 = Math.min(dimY, y0 + step);
            for (int tz = 0; tz < tzDim; tz++) {
                int z0 = tz * step;
                int z1 = Math.min(dimZ, z0 + step);
                for (int tx = 0; tx < txDim; tx++) {
                    int x0 = tx * step;
                    int x1 = Math.min(dimX, x0 + step);
                    BaseBlock found = null;
                    // Fast center probe first, then bounded scan across the stride cell.
                    int cy = y0 + (y1 - y0) / 2;
                    int cz = z0 + (z1 - z0) / 2;
                    int cx = x0 + (x1 - x0) / 2;
                    if (arr != null) {
                        BaseBlock mid = arr.getRawBlock(cx, cy, cz);
                        if (mid != null && mid.getId() != 0) {
                            found = mid;
                        } else {
                            int scanStep = Math.max(1, step / 4);
                            scan: for (int sy = y0; sy < y1; sy += scanStep) {
                                for (int sz = z0; sz < z1; sz += scanStep) {
                                    for (int sx = x0; sx < x1; sx += scanStep) {
                                        BaseBlock b = arr.getRawBlock(sx, sy, sz);
                                        if (b != null && b.getId() != 0) {
                                            found = b;
                                            break scan;
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        BaseBlock mid = clipboard.getBlock(new BlockVector(minX + cx, minY + cy, minZ + cz));
                        if (mid.getId() != 0) {
                            found = mid;
                        }
                    }

                    if (found != null) {
                        int id = found.getId();
                        int data = found.getData();
                        long key = (((long) id) << 32) | (data & 0xFFFFFFFFL);
                        Integer pIdxObj = palMap.get(key);
                        int pIdx;
                        if (pIdxObj != null) {
                            pIdx = pIdxObj;
                        } else {
                            pIdx = palIds.size();
                            if (pIdx > 65535) {
                                pIdx = 1;
                            } else {
                                palIds.add(id);
                                palData.add(data);
                                palMap.put(key, pIdx);
                            }
                        }
                        shortIdx[(ty * tzDim + tz) * txDim + tx] = (short) pIdx;
                        nonAir++;
                    }
                }
            }
        }

        int palSize = palIds.size();
        int[] finalIds = new int[palSize];
        int[] finalData = new int[palSize];
        for (int i = 0; i < palSize; i++) {
            finalIds[i] = palIds.get(i);
            finalData[i] = palData.get(i);
        }
        return new PreviewSnapshot(
            name != null && !name.isEmpty() ? name : "Thumbnail",
            "0\u00b0",
            entryId,
            0,
            0,
            0,
            0,
            txDim,
            tyDim,
            tzDim,
            0,
            0,
            0,
            nonAir,
            true,
            finalIds,
            finalData,
            shortIdx,
            null);
    }

    private static PreviewSnapshot wireframeOnly(String name, String summary, int revision, int dimensionId,
        int minRelX, int minRelY, int minRelZ, int sizeX, int sizeY, int sizeZ, int ax, int ay, int az, int nonAir) {
        return new PreviewSnapshot(
            name,
            summary,
            revision,
            dimensionId,
            minRelX,
            minRelY,
            minRelZ,
            sizeX,
            sizeY,
            sizeZ,
            ax,
            ay,
            az,
            nonAir,
            false,
            new int[] { 0 },
            new int[] { 0 },
            null,
            null);
    }

    private static final class PaletteBuilder {

        private final boolean sparse;
        private final int total;
        private final int sizeX;
        private final int sizeZ;
        private final int secX;
        private final int secZ;
        private final int maxNonAirBlocks;
        private final boolean identity;
        private final Transform transform;
        @Nullable
        private final BlockRegistry registry;
        @Nullable
        private final BlockTransformHook hook;

        private final List<Integer> palIds = new ArrayList<Integer>();
        private final List<Integer> palData = new ArrayList<Integer>();
        private final Map<Long, Integer> paletteMap = new HashMap<Long, Integer>();
        private final Map<Long, Integer> rawToPalette = new HashMap<Long, Integer>();

        private long lastRawKey = Long.MIN_VALUE;
        private int lastRawPIdx = 0;
        @Nullable
        private short[] shortIdx;
        @Nullable
        private int[] intIdx;
        @Nullable
        private short[][] sparseShort;
        @Nullable
        private int[][] sparseInt;
        private int nonAir = 0;
        private int nonEmptySections = 0;

        PaletteBuilder(boolean sparse, int total, int sizeX, int sizeZ, int secX, int secY, int secZ,
            int maxNonAirBlocks, boolean identity, Transform transform, @Nullable BlockRegistry registry,
            @Nullable BlockTransformHook hook) {
            this.sparse = sparse;
            this.total = total;
            this.sizeX = sizeX;
            this.sizeZ = sizeZ;
            this.secX = secX;
            this.secZ = secZ;
            this.maxNonAirBlocks = maxNonAirBlocks;
            this.identity = identity;
            this.transform = transform;
            this.registry = registry;
            this.hook = hook;
            if (sparse) {
                this.sparseShort = new short[secX * secY * secZ][];
            } else {
                this.shortIdx = new short[total];
            }
            this.palIds.add(0);
            this.palData.add(0);
            this.paletteMap.put(0L, 0);
        }

        int resolve(BaseBlock raw) {
            int rawId = raw.getId();
            if (rawId == 0) {
                return 0;
            }
            if (identity || !raw.hasNbtData()) {
                int rawData = raw.getData();
                long rawKey = (((long) rawId) << 32) | (rawData & 0xFFFFFFFFL);
                if (rawKey == lastRawKey) {
                    return lastRawPIdx;
                }
                Integer cached = rawToPalette.get(rawKey);
                if (cached != null) {
                    lastRawKey = rawKey;
                    lastRawPIdx = cached;
                    return cached;
                }

                int id = rawId;
                int data = rawData;
                if (!identity) {
                    BaseBlock copy = new BaseBlock(rawId, rawData);
                    try {
                        if (registry != null) {
                            BlockTransformExtent.transform(copy, transform, registry);
                        }
                        if (hook != null) {
                            copy = hook.transformBlock(copy, transform);
                        }
                        id = copy.getId();
                        data = copy.getData();
                    } catch (Throwable ignored) {
                        id = rawId;
                        data = rawData;
                    }
                }

                int pIdx = id == 0 ? 0 : registerPalette(id, data);
                rawToPalette.put(rawKey, pIdx);
                lastRawKey = rawKey;
                lastRawPIdx = pIdx;
                return pIdx;
            }

            BaseBlock block = new BaseBlock(raw);
            try {
                if (registry != null) {
                    BlockTransformExtent.transform(block, transform, registry);
                }
                if (hook != null) {
                    block = hook.transformBlock(block, transform);
                }
            } catch (Throwable ignored) {
                return registerPalette(rawId, raw.getData());
            }
            int id = block.getId();
            return id == 0 ? 0 : registerPalette(id, block.getData());
        }

        private int registerPalette(int id, int data) {
            long key = (((long) id) << 32) | (data & 0xFFFFFFFFL);
            Integer existingIdx = paletteMap.get(key);
            if (existingIdx != null) {
                return existingIdx;
            }
            int pIdx = palIds.size();
            palIds.add(id);
            palData.add(data);
            paletteMap.put(key, pIdx);

            if (pIdx > 65535) {
                if (sparse && sparseShort != null) {
                    sparseInt = new int[sparseShort.length][];
                    for (int s = 0; s < sparseShort.length; s++) {
                        short[] oldSec = sparseShort[s];
                        if (oldSec != null) {
                            int[] newSec = new int[SECTION_VOLUME];
                            for (int i = 0; i < SECTION_VOLUME; i++) {
                                newSec[i] = oldSec[i] & 0xFFFF;
                            }
                            sparseInt[s] = newSec;
                        }
                    }
                    sparseShort = null;
                } else if (!sparse && shortIdx != null) {
                    intIdx = new int[total];
                    for (int i = 0; i < total; i++) {
                        intIdx[i] = shortIdx[i] & 0xFFFF;
                    }
                    shortIdx = null;
                }
            }
            return pIdx;
        }

        boolean put(int lx, int ly, int lz, int pIdx) {
            if (sparse) {
                int secIdx = ((ly >> 4) * secZ + (lz >> 4)) * secX + (lx >> 4);
                int inSec = ((ly & 15) << 8) | ((lz & 15) << 4) | (lx & 15);
                if (sparseShort != null) {
                    short[] sec = sparseShort[secIdx];
                    if (sec == null) {
                        if (nonEmptySections >= MAX_SPARSE_NON_EMPTY_SECTIONS) {
                            return false;
                        }
                        sec = new short[SECTION_VOLUME];
                        sparseShort[secIdx] = sec;
                        nonEmptySections++;
                    }
                    if ((sec[inSec] & 0xFFFF) == 0) {
                        if (maxNonAirBlocks > 0 && nonAir >= maxNonAirBlocks) {
                            return false;
                        }
                        nonAir++;
                    }
                    sec[inSec] = (short) pIdx;
                } else {
                    int[] sec = sparseInt[secIdx];
                    if (sec == null) {
                        if (nonEmptySections >= MAX_SPARSE_NON_EMPTY_SECTIONS) {
                            return false;
                        }
                        sec = new int[SECTION_VOLUME];
                        sparseInt[secIdx] = sec;
                        nonEmptySections++;
                    }
                    if (sec[inSec] == 0) {
                        if (maxNonAirBlocks > 0 && nonAir >= maxNonAirBlocks) {
                            return false;
                        }
                        nonAir++;
                    }
                    sec[inSec] = pIdx;
                }
                return true;
            }

            int gridIdx = (ly * sizeZ + lz) * sizeX + lx;
            if (shortIdx != null) {
                if ((shortIdx[gridIdx] & 0xFFFF) == 0) {
                    if (maxNonAirBlocks > 0 && nonAir >= maxNonAirBlocks) {
                        return false;
                    }
                    nonAir++;
                }
                shortIdx[gridIdx] = (short) pIdx;
            } else {
                if (intIdx[gridIdx] == 0) {
                    if (maxNonAirBlocks > 0 && nonAir >= maxNonAirBlocks) {
                        return false;
                    }
                    nonAir++;
                }
                intIdx[gridIdx] = pIdx;
            }
            return true;
        }
    }

    @Override
    public String toString() {
        return "PreviewSnapshot{" + name
            + " "
            + sizeX
            + "x"
            + sizeY
            + "x"
            + sizeZ
            + ", nonAir="
            + nonAirBlockCount
            + ", sparse="
            + sparse
            + ", sections="
            + nonEmptySectionCount
            + ", blocksIncluded="
            + blocksIncluded
            + ", palette="
            + Arrays.toString(new int[] { paletteBlockIds.length })
            + '}';
    }
}
