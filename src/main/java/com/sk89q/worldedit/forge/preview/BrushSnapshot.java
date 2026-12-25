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

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import javax.annotation.Nullable;

import com.sk89q.worldedit.LocalSession;
import com.sk89q.worldedit.Vector;
import com.sk89q.worldedit.blocks.BaseBlock;
import com.sk89q.worldedit.blocks.BlockID;
import com.sk89q.worldedit.blocks.BlockType;
import com.sk89q.worldedit.command.tool.BrushTool;
import com.sk89q.worldedit.command.tool.DistanceWand;
import com.sk89q.worldedit.command.tool.LongRangeBuildTool;
import com.sk89q.worldedit.command.tool.Tool;
import com.sk89q.worldedit.command.tool.brush.Brush;
import com.sk89q.worldedit.command.tool.brush.ButcherBrush;
import com.sk89q.worldedit.command.tool.brush.ClipboardBrush;
import com.sk89q.worldedit.command.tool.brush.CylinderBrush;
import com.sk89q.worldedit.command.tool.brush.GravityBrush;
import com.sk89q.worldedit.command.tool.brush.HollowCylinderBrush;
import com.sk89q.worldedit.command.tool.brush.HollowSphereBrush;
import com.sk89q.worldedit.command.tool.brush.OperationFactoryBrush;
import com.sk89q.worldedit.command.tool.brush.SmoothBrush;
import com.sk89q.worldedit.command.tool.brush.SphereBrush;
import com.sk89q.worldedit.extent.clipboard.Clipboard;
import com.sk89q.worldedit.function.pattern.BlockPattern;
import com.sk89q.worldedit.function.pattern.Pattern;
import com.sk89q.worldedit.function.pattern.RandomPattern;
import com.sk89q.worldedit.math.transform.Transform;
import com.sk89q.worldedit.regions.Region;
import com.sk89q.worldedit.regions.factory.CuboidRegionFactory;
import com.sk89q.worldedit.regions.factory.CylinderRegionFactory;
import com.sk89q.worldedit.regions.factory.RegionFactory;
import com.sk89q.worldedit.regions.factory.SphereRegionFactory;
import com.sk89q.worldedit.session.ClipboardHolder;

/**
 * Immutable, platform-agnostic snapshot of all brushes and long-range build tools bound in a player's
 * {@link LocalSession}, used for automatic live voxel/ghost-block previewing on the client.
 *
 * <p>
 * Safe on dedicated servers (zero client or OpenGL imports).
 * </p>
 */
public final class BrushSnapshot {

    public static final byte KIND_SPHERE = 0;
    public static final byte KIND_CYLINDER = 1;
    public static final byte KIND_SHAPED_CUBOID = 2;
    public static final byte KIND_SHAPED_SPHERE = 3;
    public static final byte KIND_SHAPED_CYL = 4;
    public static final byte KIND_SMOOTH = 5;
    public static final byte KIND_GRAVITY = 6;
    public static final byte KIND_EXTINGUISH = 7;
    public static final byte KIND_BUTCHER = 8;
    public static final byte KIND_CLIPBOARD = 9;
    public static final byte KIND_LRBUILD = 10;

    public static final int MAX_SYNC_ENTRIES = 64;
    public static final BrushSnapshot EMPTY = new BrushSnapshot(Collections.<Entry>emptyList());

    private final List<Entry> entries;

    public BrushSnapshot(@Nullable List<Entry> entries) {
        if (entries == null || entries.isEmpty()) {
            this.entries = Collections.emptyList();
        } else {
            this.entries = Collections.unmodifiableList(new ArrayList<Entry>(entries));
        }
    }

    public List<Entry> getEntries() {
        return entries;
    }

    public boolean isEmpty() {
        return entries.isEmpty();
    }

    @Nullable
    public Entry getForItem(int itemId) {
        for (Entry entry : entries) {
            if (entry.getItemId() == itemId) {
                return entry;
            }
        }
        return null;
    }

    public static BrushSnapshot fromSession(@Nullable LocalSession session) {
        if (session == null) {
            return EMPTY;
        }
        Map<Integer, Tool> tools = session.getBoundTools();
        if (tools.isEmpty()) {
            return EMPTY;
        }
        List<Entry> list = new ArrayList<Entry>();
        for (Map.Entry<Integer, Tool> mapEntry : tools.entrySet()) {
            if (list.size() >= MAX_SYNC_ENTRIES) {
                break;
            }
            Integer key = mapEntry.getKey();
            if (key == null) {
                continue;
            }
            Entry entry = fromTool(key.intValue(), mapEntry.getValue());
            if (entry != null) {
                list.add(entry);
            }
        }
        return list.isEmpty() ? EMPTY : new BrushSnapshot(list);
    }

    @Nullable
    public static Entry fromTool(int itemId, @Nullable Tool tool) {
        if (tool == null || tool instanceof DistanceWand || !(tool instanceof BrushTool)) {
            return null;
        }
        BrushTool bt = (BrushTool) tool;
        int range = bt.getRange();
        double radius = Math.max(0.0D, bt.getSize());
        String maskLabel = safeString(bt.getMaskLabel());
        if (maskLabel.isEmpty() && bt.getMask() != null) {
            maskLabel = bt.getMask()
                .getClass()
                .getSimpleName();
        }

        if (bt instanceof LongRangeBuildTool) {
            LongRangeBuildTool lr = (LongRangeBuildTool) bt;
            BaseBlock primary = lr.getPrimaryBlock();
            int bid = primary != null ? primary.getId() : 0;
            int bmeta = primary != null ? primary.getData() : 0;
            String matLabel = describeBlock(bid, bmeta);
            return new Entry(
                itemId,
                KIND_LRBUILD,
                false,
                0.0D,
                1,
                range,
                true,
                bid,
                bmeta,
                "LR Build",
                matLabel,
                "",
                1,
                1,
                1,
                0,
                0,
                0);
        }

        Brush brush = bt.getBrush();
        if (brush == null) {
            return null;
        }
        String opLabel = safeString(bt.getOperationLabel());
        String rawMatLabel = safeString(bt.getMaterialLabel());

        if (brush instanceof SphereBrush || brush instanceof HollowSphereBrush) {
            boolean isEx = "Extinguish".equals(opLabel);
            boolean hollow = brush instanceof HollowSphereBrush;
            if (isEx) {
                return new Entry(
                    itemId,
                    KIND_EXTINGUISH,
                    false,
                    radius,
                    1,
                    range,
                    true,
                    0,
                    0,
                    "Extinguish",
                    "air",
                    maskLabel.isEmpty() ? "fire" : maskLabel,
                    0,
                    0,
                    0,
                    0,
                    0,
                    0);
            }
            int[] block = extractPatternBlock(bt.getMaterial(), BlockID.COBBLESTONE);
            String matLabel = rawMatLabel.isEmpty() ? describeBlock(block[0], block[1]) : rawMatLabel;
            return new Entry(
                itemId,
                KIND_SPHERE,
                hollow,
                radius,
                1,
                range,
                true,
                block[0],
                block[1],
                hollow ? "Hollow Sphere" : "Sphere",
                matLabel,
                maskLabel,
                0,
                0,
                0,
                0,
                0,
                0);
        }

        if (brush instanceof CylinderBrush || brush instanceof HollowCylinderBrush) {
            boolean hollow = brush instanceof HollowCylinderBrush;
            int height = hollow ? ((HollowCylinderBrush) brush).getHeight() : ((CylinderBrush) brush).getHeight();
            int[] block = extractPatternBlock(bt.getMaterial(), BlockID.COBBLESTONE);
            String matLabel = rawMatLabel.isEmpty() ? describeBlock(block[0], block[1]) : rawMatLabel;
            return new Entry(
                itemId,
                KIND_CYLINDER,
                hollow,
                radius,
                height,
                range,
                true,
                block[0],
                block[1],
                hollow ? "Hollow Cyl" : "Cylinder",
                matLabel,
                maskLabel,
                0,
                0,
                0,
                0,
                0,
                0);
        }

        if (brush instanceof OperationFactoryBrush) {
            OperationFactoryBrush ofb = (OperationFactoryBrush) brush;
            RegionFactory rf = ofb.getRegionFactory();
            byte kind;
            String shapeName;
            int height = 1;
            if (rf instanceof CuboidRegionFactory) {
                kind = KIND_SHAPED_CUBOID;
                shapeName = "Cuboid";
            } else if (rf instanceof SphereRegionFactory) {
                kind = KIND_SHAPED_SPHERE;
                shapeName = "Sphere";
            } else if (rf instanceof CylinderRegionFactory) {
                kind = KIND_SHAPED_CYL;
                shapeName = "Cyl";
                height = Math.max(1, (int) Math.round(((CylinderRegionFactory) rf).getHeight()));
            } else {
                kind = KIND_SHAPED_CUBOID;
                shapeName = "Area";
            }

            boolean hasBlock = bt.getMaterial() != null;
            int bid = 0;
            int bmeta = 0;
            String matLabel = rawMatLabel;
            if (hasBlock) {
                int[] block = extractPatternBlock(bt.getMaterial(), BlockID.STONE);
                bid = block[0];
                bmeta = block[1];
                if (matLabel.isEmpty()) {
                    matLabel = describeBlock(bid, bmeta);
                }
            }
            String label = (opLabel.isEmpty() ? "Brush" : opLabel) + " " + shapeName;
            return new Entry(
                itemId,
                kind,
                false,
                radius,
                height,
                range,
                hasBlock,
                bid,
                bmeta,
                label,
                matLabel,
                maskLabel,
                0,
                0,
                0,
                0,
                0,
                0);
        }

        if (brush instanceof SmoothBrush) {
            SmoothBrush sb = (SmoothBrush) brush;
            return new Entry(
                itemId,
                KIND_SMOOTH,
                false,
                radius,
                sb.getIterations(),
                range,
                false,
                0,
                0,
                sb.isNaturalOnly() ? "Smooth (Nat)" : "Smooth",
                "",
                maskLabel,
                0,
                0,
                0,
                0,
                0,
                0);
        }

        if (brush instanceof GravityBrush) {
            GravityBrush gb = (GravityBrush) brush;
            return new Entry(
                itemId,
                KIND_GRAVITY,
                false,
                radius,
                gb.isFullHeight() ? 1 : 0,
                range,
                false,
                0,
                0,
                gb.isFullHeight() ? "Gravity (Full)" : "Gravity",
                "",
                maskLabel,
                0,
                0,
                0,
                0,
                0,
                0);
        }

        if (brush instanceof ButcherBrush) {
            return new Entry(
                itemId,
                KIND_BUTCHER,
                false,
                radius,
                1,
                range,
                false,
                0,
                0,
                "Butcher",
                "",
                maskLabel,
                0,
                0,
                0,
                0,
                0,
                0);
        }

        if (brush instanceof ClipboardBrush) {
            ClipboardBrush cb = (ClipboardBrush) brush;
            ClipboardHolder holder = cb.getClipboardHolder();
            int sizeX = 1;
            int sizeY = 1;
            int sizeZ = 1;
            int offX = 0;
            int offY = 0;
            int offZ = 0;
            if (holder != null && holder.getClipboard() != null) {
                Clipboard clipboard = holder.getClipboard();
                Transform transform = holder.getTransform();
                Region region = clipboard.getRegion();
                Vector origin = clipboard.getOrigin();
                Vector min = region.getMinimumPoint();
                Vector max = region.getMaximumPoint();
                Vector centerOffset = region.getCenter()
                    .subtract(origin);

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
                    if (!cb.isUsingOrigin()) {
                        rel = rel.subtract(centerOffset);
                    }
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
                sizeX = Math.max(1, maxRelX - minRelX + 1);
                sizeY = Math.max(1, maxRelY - minRelY + 1);
                sizeZ = Math.max(1, maxRelZ - minRelZ + 1);
                offX = minRelX;
                offY = minRelY;
                offZ = minRelZ;
            }
            return new Entry(
                itemId,
                KIND_CLIPBOARD,
                false,
                radius,
                cb.isIgnoreAirBlocks() ? 1 : 0,
                range,
                false,
                0,
                0,
                cb.isUsingOrigin() ? "Clipboard (Orig)" : "Clipboard",
                "",
                maskLabel,
                sizeX,
                sizeY,
                sizeZ,
                offX,
                offY,
                offZ);
        }

        return null;
    }

    private static int[] extractPatternBlock(@Nullable Pattern pattern, int defaultBlockId) {
        if (pattern instanceof BlockPattern) {
            BaseBlock block = ((BlockPattern) pattern).getBlock();
            return new int[] { block.getId(), block.getData() };
        }
        if (pattern instanceof RandomPattern) {
            BaseBlock dom = ((RandomPattern) pattern).getDominantBlock();
            if (dom != null) {
                return new int[] { dom.getId(), dom.getData() };
            }
        }
        if (pattern != null) {
            try {
                BaseBlock sample = pattern.apply(Vector.ZERO);
                if (sample != null) {
                    return new int[] { sample.getId(), sample.getData() };
                }
            } catch (RuntimeException ignored) {}
        }
        return new int[] { defaultBlockId, 0 };
    }

    private static String describeBlock(int id, int meta) {
        if (id == 0) {
            return "air";
        }
        String name = BlockType.nameOf(id);
        if (name == null || name.isEmpty() || "?".equals(name)) {
            name = String.valueOf(id);
        }
        return meta != 0 ? name + ":" + meta : name;
    }

    private static String safeString(@Nullable String s) {
        return s != null ? s.trim() : "";
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof BrushSnapshot)) return false;
        BrushSnapshot other = (BrushSnapshot) o;
        return entries.equals(other.entries);
    }

    @Override
    public int hashCode() {
        return entries.hashCode();
    }

    /**
     * Immutable description of a single bound brush or long-range build tool.
     */
    public static final class Entry {

        private final int itemId;
        private final byte brushKind;
        private final boolean hollow;
        private final double radius;
        private final int height;
        private final int range;
        private final boolean hasBlock;
        private final int blockId;
        private final int blockMeta;
        private final String brushLabel;
        private final String materialLabel;
        private final String maskLabel;
        private final int clipSizeX;
        private final int clipSizeY;
        private final int clipSizeZ;
        private final int clipOffsetX;
        private final int clipOffsetY;
        private final int clipOffsetZ;
        private transient String cachedGeometryKey;

        public Entry(int itemId, byte brushKind, boolean hollow, double radius, int height, int range, boolean hasBlock,
            int blockId, int blockMeta, @Nullable String brushLabel, @Nullable String materialLabel,
            @Nullable String maskLabel, int clipSizeX, int clipSizeY, int clipSizeZ, int clipOffsetX, int clipOffsetY,
            int clipOffsetZ) {
            this.itemId = itemId;
            this.brushKind = brushKind;
            this.hollow = hollow;
            this.radius = radius;
            this.height = height;
            this.range = range;
            this.hasBlock = hasBlock;
            this.blockId = blockId;
            this.blockMeta = blockMeta;
            this.brushLabel = safeString(brushLabel);
            this.materialLabel = safeString(materialLabel);
            this.maskLabel = safeString(maskLabel);
            this.clipSizeX = clipSizeX;
            this.clipSizeY = clipSizeY;
            this.clipSizeZ = clipSizeZ;
            this.clipOffsetX = clipOffsetX;
            this.clipOffsetY = clipOffsetY;
            this.clipOffsetZ = clipOffsetZ;
        }

        public int getItemId() {
            return itemId;
        }

        public byte getBrushKind() {
            return brushKind;
        }

        public boolean isHollow() {
            return hollow;
        }

        public double getRadius() {
            return radius;
        }

        public int getHeight() {
            return height;
        }

        public int getRange() {
            return range;
        }

        public boolean hasBlock() {
            return hasBlock;
        }

        public int getBlockId() {
            return blockId;
        }

        public int getBlockMeta() {
            return blockMeta;
        }

        public String getBrushLabel() {
            return brushLabel;
        }

        public String getMaterialLabel() {
            return materialLabel;
        }

        public String getMaskLabel() {
            return maskLabel;
        }

        public int getClipSizeX() {
            return clipSizeX;
        }

        public int getClipSizeY() {
            return clipSizeY;
        }

        public int getClipSizeZ() {
            return clipSizeZ;
        }

        public int getClipOffsetX() {
            return clipOffsetX;
        }

        public int getClipOffsetY() {
            return clipOffsetY;
        }

        public int getClipOffsetZ() {
            return clipOffsetZ;
        }

        /**
         * Builds a {@link SelectionSnapshot} centered at {@code (0, 0, 0)} WITHOUT {@code [0, 255]} Y-clamping so the
         * client can cache origin-relative OpenGL display lists across camera movement.
         */
        public SelectionSnapshot toRelativeSelectionSnapshot() {
            return buildSelectionSnapshot(0, 0, 0, 0, false);
        }

        /**
         * Builds a world-space {@link SelectionSnapshot} matching WorldEdit's exact voxel shape when applied at
         * {@code (tx, ty, tz)}.
         */
        public SelectionSnapshot toSelectionSnapshotAt(int tx, int ty, int tz, int dimensionId) {
            return buildSelectionSnapshot(tx, ty, tz, dimensionId, true);
        }

        private SelectionSnapshot buildSelectionSnapshot(int tx, int ty, int tz, int dimId, boolean clampWorldY) {
            int ir = (int) Math.floor(radius);
            switch (brushKind) {
                case KIND_SPHERE:
                case KIND_EXTINGUISH:
                case KIND_SHAPED_SPHERE: {
                    double r = Math.max(0.0D, radius);
                    int minY = ty - (int) Math.floor(r);
                    int maxY = ty + (int) Math.floor(r);
                    return new SelectionSnapshot(
                        dimId,
                        SelectionSnapshot.MODE_SPHERE,
                        true,
                        true,
                        tx,
                        ty,
                        tz,
                        false,
                        0,
                        0,
                        0,
                        r,
                        r,
                        r,
                        clampY(minY, clampWorldY),
                        clampY(maxY, clampWorldY),
                        null,
                        null,
                        null,
                        0);
                }
                case KIND_CYLINDER: {
                    double r = Math.max(0.0D, radius);
                    int h = height == 0 ? 1 : height;
                    int minY;
                    int maxY;
                    if (h > 0) {
                        minY = ty;
                        maxY = ty + h - 1;
                    } else {
                        minY = ty + h;
                        maxY = ty - 1;
                    }
                    return new SelectionSnapshot(
                        dimId,
                        SelectionSnapshot.MODE_CYLINDER,
                        true,
                        true,
                        tx,
                        minY,
                        tz,
                        false,
                        0,
                        0,
                        0,
                        r,
                        0.0D,
                        r,
                        clampY(minY, clampWorldY),
                        clampY(maxY, clampWorldY),
                        null,
                        null,
                        null,
                        0);
                }
                case KIND_SHAPED_CYL: {
                    double r = Math.max(0.0D, radius);
                    int halfH = Math.max(0, height) / 2;
                    int minY = ty - halfH;
                    int maxY = ty + halfH;
                    return new SelectionSnapshot(
                        dimId,
                        SelectionSnapshot.MODE_CYLINDER,
                        true,
                        true,
                        tx,
                        minY,
                        tz,
                        false,
                        0,
                        0,
                        0,
                        r,
                        0.0D,
                        r,
                        clampY(minY, clampWorldY),
                        clampY(maxY, clampWorldY),
                        null,
                        null,
                        null,
                        0);
                }
                case KIND_SHAPED_CUBOID: {
                    int minY = clampY(ty - ir, clampWorldY);
                    int maxY = clampY(ty + ir, clampWorldY);
                    return cuboid(dimId, tx - ir, minY, tz - ir, tx + ir, maxY, tz + ir);
                }
                case KIND_SMOOTH: {
                    int minY = clampY(ty - ir, clampWorldY);
                    int maxY = clampY(ty + ir + 10, clampWorldY);
                    return cuboid(dimId, tx - ir, minY, tz - ir, tx + ir, maxY, tz + ir);
                }
                case KIND_GRAVITY: {
                    int offMin = Math.max(0, ir - 1);
                    int minY = clampY(ty - offMin, clampWorldY);
                    int maxY = height == 1 ? (clampWorldY ? 255 : ty + Math.max(16, ir + 16))
                        : clampY(ty + ir, clampWorldY);
                    return cuboid(dimId, tx - offMin, minY, tz - offMin, tx + ir, maxY, tz + ir);
                }
                case KIND_BUTCHER: {
                    double r = Math.max(0.0D, radius);
                    int minY = clampY(ty - ir, clampWorldY);
                    int maxY = clampY(ty + ir, clampWorldY);
                    return new SelectionSnapshot(
                        dimId,
                        SelectionSnapshot.MODE_CYLINDER,
                        true,
                        true,
                        tx,
                        minY,
                        tz,
                        false,
                        0,
                        0,
                        0,
                        r,
                        0.0D,
                        r,
                        minY,
                        maxY,
                        null,
                        null,
                        null,
                        0);
                }
                case KIND_CLIPBOARD: {
                    int x1 = tx + clipOffsetX;
                    int y1 = clampY(ty + clipOffsetY, clampWorldY);
                    int z1 = tz + clipOffsetZ;
                    int x2 = x1 + Math.max(1, clipSizeX) - 1;
                    int y2 = clampY(ty + clipOffsetY + Math.max(1, clipSizeY) - 1, clampWorldY);
                    int z2 = z1 + Math.max(1, clipSizeZ) - 1;
                    return cuboid(dimId, x1, y1, z1, x2, y2, z2);
                }
                case KIND_LRBUILD:
                default:
                    return cuboid(dimId, tx, clampY(ty, clampWorldY), tz, tx, clampY(ty, clampWorldY), tz);
            }
        }

        private static SelectionSnapshot cuboid(int dimId, int x1, int y1, int z1, int x2, int y2, int z2) {
            return new SelectionSnapshot(
                dimId,
                SelectionSnapshot.MODE_CUBOID,
                true,
                true,
                x1,
                y1,
                z1,
                true,
                x2,
                y2,
                z2,
                0.0D,
                0.0D,
                0.0D,
                Math.min(y1, y2),
                Math.max(y1, y2),
                null,
                null,
                null,
                0);
        }

        private static int clampY(int y, boolean clamp) {
            if (!clamp) {
                return y;
            }
            if (y < 0) return 0;
            if (y > 255) return 255;
            return y;
        }

        public String getDimensionSummary() {
            int ir = (int) Math.floor(radius);
            int diam = ir * 2 + 1;
            switch (brushKind) {
                case KIND_SPHERE:
                case KIND_EXTINGUISH:
                case KIND_SHAPED_SPHERE:
                    return "R:" + formatNum(radius) + " \u00d8" + diam;
                case KIND_CYLINDER:
                case KIND_SHAPED_CYL:
                    return "R:" + formatNum(radius) + " H:" + height;
                case KIND_SHAPED_CUBOID:
                    return diam + "x" + diam + "x" + diam;
                case KIND_SMOOTH:
                    return diam + "x" + (diam + 10) + "x" + diam + " " + height + "x";
                case KIND_GRAVITY:
                    return height == 1 ? ("R:" + formatNum(radius) + " FullY") : ("R:" + formatNum(radius));
                case KIND_BUTCHER:
                    return "R:" + formatNum(radius) + " H:" + diam;
                case KIND_CLIPBOARD:
                    return clipSizeX + "x" + clipSizeY + "x" + clipSizeZ;
                case KIND_LRBUILD:
                    return "1x1x1";
                default:
                    return "";
            }
        }

        public String getGeometryCacheKey() {
            String key = cachedGeometryKey;
            if (key == null) {
                key = brushKind + "|"
                    + hollow
                    + "|"
                    + Double.doubleToLongBits(radius)
                    + "|"
                    + height
                    + "|"
                    + hasBlock
                    + "|"
                    + blockId
                    + "|"
                    + blockMeta
                    + "|"
                    + clipSizeX
                    + "|"
                    + clipSizeY
                    + "|"
                    + clipSizeZ
                    + "|"
                    + clipOffsetX
                    + "|"
                    + clipOffsetY
                    + "|"
                    + clipOffsetZ;
                cachedGeometryKey = key;
            }
            return key;
        }

        private static String formatNum(double v) {
            if (Math.abs(v - Math.rint(v)) < 0.001D) {
                return String.valueOf((long) Math.rint(v));
            }
            return String.format("%.1f", v);
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (!(o instanceof Entry)) return false;
            Entry e = (Entry) o;
            return itemId == e.itemId && brushKind == e.brushKind
                && hollow == e.hollow
                && Double.compare(radius, e.radius) == 0
                && height == e.height
                && range == e.range
                && hasBlock == e.hasBlock
                && blockId == e.blockId
                && blockMeta == e.blockMeta
                && clipSizeX == e.clipSizeX
                && clipSizeY == e.clipSizeY
                && clipSizeZ == e.clipSizeZ
                && clipOffsetX == e.clipOffsetX
                && clipOffsetY == e.clipOffsetY
                && clipOffsetZ == e.clipOffsetZ
                && brushLabel.equals(e.brushLabel)
                && materialLabel.equals(e.materialLabel)
                && maskLabel.equals(e.maskLabel);
        }

        @Override
        public int hashCode() {
            return Objects.hash(
                itemId,
                brushKind,
                hollow,
                radius,
                height,
                range,
                hasBlock,
                blockId,
                blockMeta,
                brushLabel,
                materialLabel,
                maskLabel,
                clipSizeX,
                clipSizeY,
                clipSizeZ,
                clipOffsetX,
                clipOffsetY,
                clipOffsetZ);
        }
    }
}
