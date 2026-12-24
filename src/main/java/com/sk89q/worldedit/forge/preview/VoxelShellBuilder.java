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

import java.util.Arrays;

import com.sk89q.worldedit.Vector;
import com.sk89q.worldedit.regions.ConvexPolyhedralRegion;
import com.sk89q.worldedit.regions.Polygonal2DRegion;
import com.sk89q.worldedit.regions.Region;

/**
 * Builds an exact, block-aligned Minecraft voxel outer shell (no smooth curves) matching WorldEdit's region inclusion
 * math for all 7 selection modes, plus a server-side boundary predicate for hollow filling.
 *
 * <p>
 * Pure Java, safe on dedicated servers (zero client or OpenGL imports).
 * </p>
 */
public final class VoxelShellBuilder {

    public static final byte FACE_NEG_X = 1;
    public static final byte FACE_POS_X = 2;
    public static final byte FACE_NEG_Y = 4;
    public static final byte FACE_POS_Y = 8;
    public static final byte FACE_NEG_Z = 16;
    public static final byte FACE_POS_Z = 32;

    private VoxelShellBuilder() {}

    /**
     * Immutable array-backed list of exposed voxel cells and their exposed face bitmasks.
     */
    public static final class VoxelShell {

        public static final VoxelShell EMPTY = new VoxelShell(
            new int[0],
            new int[0],
            new int[0],
            new byte[0],
            0,
            0,
            false,
            1);

        public final int[] x;
        public final int[] y;
        public final int[] z;
        public final byte[] faceMask;
        public final int count;
        public final int estimatedShellBlocks;
        public final boolean decimated;
        public final int stride;

        VoxelShell(int[] x, int[] y, int[] z, byte[] faceMask, int count, int estimatedShellBlocks, boolean decimated,
            int stride) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.faceMask = faceMask;
            this.count = count;
            this.estimatedShellBlocks = estimatedShellBlocks;
            this.decimated = decimated;
            this.stride = stride;
        }
    }

    /**
     * Returns {@code true} iff {@code pt} is inside {@code region} and at least one 6-connected integer neighbor is
     * outside {@code region}.
     */
    public static boolean isOnRegionBoundary(Region region, Vector pt) {
        if (!region.contains(pt)) {
            return false;
        }
        int x = pt.getBlockX();
        int y = pt.getBlockY();
        int z = pt.getBlockZ();
        return !region.contains(new Vector(x - 1, y, z)) || !region.contains(new Vector(x + 1, y, z))
            || !region.contains(new Vector(x, y - 1, z))
            || !region.contains(new Vector(x, y + 1, z))
            || !region.contains(new Vector(x, y, z - 1))
            || !region.contains(new Vector(x, y, z + 1));
    }

    public static VoxelShell build(SelectionSnapshot snapshot, int maxSurfaceBlocks) {
        if (snapshot == null || !snapshot.isDefined()) {
            return VoxelShell.EMPTY;
        }
        int cap = Math.max(1024, maxSurfaceBlocks);
        switch (snapshot.getMode()) {
            case SelectionSnapshot.MODE_CUBOID:
            case SelectionSnapshot.MODE_EXTEND:
                return buildCuboid(snapshot, cap);
            case SelectionSnapshot.MODE_SPHERE:
            case SelectionSnapshot.MODE_ELLIPSOID:
                return buildEllipsoid(snapshot, cap);
            case SelectionSnapshot.MODE_CYLINDER:
                return buildCylinder(snapshot, cap);
            case SelectionSnapshot.MODE_POLY:
                return buildPoly2D(snapshot, cap);
            case SelectionSnapshot.MODE_CONVEX:
                return buildConvex(snapshot, cap);
            default:
                return VoxelShell.EMPTY;
        }
    }

    private static int chooseStride(double estimatedSurface, int maxSurfaceBlocks) {
        if (estimatedSurface <= maxSurfaceBlocks) {
            return 1;
        }
        int stride = (int) Math.ceil(Math.sqrt(estimatedSurface / Math.max(1.0D, maxSurfaceBlocks)));
        if (stride < 2) {
            return 2;
        }
        // Round up to a power of 2 for crisp block-aligned stepping
        int p = 1;
        while (p < stride && p < 64) {
            p <<= 1;
        }
        return p;
    }

    private static VoxelShell buildCuboid(SelectionSnapshot snap, int maxSurfaceBlocks) {
        int minX = Math.min(snap.getPrimaryX(), snap.getSecondaryX());
        int minY = Math.min(snap.getPrimaryY(), snap.getSecondaryY());
        int minZ = Math.min(snap.getPrimaryZ(), snap.getSecondaryZ());
        int maxX = Math.max(snap.getPrimaryX(), snap.getSecondaryX());
        int maxY = Math.max(snap.getPrimaryY(), snap.getSecondaryY());
        int maxZ = Math.max(snap.getPrimaryZ(), snap.getSecondaryZ());

        long w = (long) maxX - minX + 1L;
        long h = (long) maxY - minY + 1L;
        long l = (long) maxZ - minZ + 1L;
        long exactShell = (w == 1 || h == 1 || l == 1) ? w * h * l : (w * h * l - (w - 2) * (h - 2) * (l - 2));
        double estFaces = 2.0D * (w * h + w * l + h * l);
        int stride = chooseStride(estFaces, maxSurfaceBlocks);

        if (stride > 1) {
            // For huge cuboids, emit the 6 outer faces as clean single giant quads? Wait: keep block-aligned tiles
            // inside maxSurfaceBlocks using stride so rendering stays crisp and fast.
            return buildCuboidStrided(minX, minY, minZ, maxX, maxY, maxZ, stride, exactShell, maxSurfaceBlocks);
        }

        Builder out = new Builder((int) Math.min(exactShell, maxSurfaceBlocks), maxSurfaceBlocks);
        for (int x = minX; x <= maxX; x++) {
            byte mx = 0;
            if (x == minX) mx |= FACE_NEG_X;
            if (x == maxX) mx |= FACE_POS_X;
            for (int y = minY; y <= maxY; y++) {
                byte mxy = mx;
                if (y == minY) mxy |= FACE_NEG_Y;
                if (y == maxY) mxy |= FACE_POS_Y;
                if (mxy != 0) {
                    for (int z = minZ; z <= maxZ; z++) {
                        byte mask = mxy;
                        if (z == minZ) mask |= FACE_NEG_Z;
                        if (z == maxZ) mask |= FACE_POS_Z;
                        out.add(x, y, z, mask);
                    }
                } else {
                    out.add(x, y, minZ, minZ == maxZ ? (byte) (FACE_NEG_Z | FACE_POS_Z) : FACE_NEG_Z);
                    if (maxZ > minZ) {
                        out.add(x, y, maxZ, FACE_POS_Z);
                    }
                }
            }
        }
        return out.finish((int) Math.min(Integer.MAX_VALUE, exactShell), false, 1);
    }

    private static VoxelShell buildCuboidStrided(int minX, int minY, int minZ, int maxX, int maxY, int maxZ, int stride,
        long exactShell, int maxSurfaceBlocks) {
        Builder out = new Builder(Math.min(maxSurfaceBlocks, 4096), maxSurfaceBlocks);
        int lastZ = minZ + ((maxZ - minZ) / stride) * stride;
        for (int x = minX; x <= maxX; x += stride) {
            boolean isMinX = x == minX;
            boolean isMaxX = x + stride > maxX;
            for (int y = minY; y <= maxY; y += stride) {
                boolean isMinY = y == minY;
                boolean isMaxY = y + stride > maxY;
                byte mxy = 0;
                if (isMinX) mxy |= FACE_NEG_X;
                if (isMaxX) mxy |= FACE_POS_X;
                if (isMinY) mxy |= FACE_NEG_Y;
                if (isMaxY) mxy |= FACE_POS_Y;
                if (mxy != 0) {
                    for (int z = minZ; z <= lastZ; z += stride) {
                        byte mask = mxy;
                        if (z == minZ) mask |= FACE_NEG_Z;
                        if (z == lastZ) mask |= FACE_POS_Z;
                        out.add(x, y, z, mask);
                    }
                } else {
                    out.add(x, y, minZ, minZ == lastZ ? (byte) (FACE_NEG_Z | FACE_POS_Z) : FACE_NEG_Z);
                    if (lastZ > minZ) {
                        out.add(x, y, lastZ, FACE_POS_Z);
                    }
                }
            }
        }
        return out.finish((int) Math.min(Integer.MAX_VALUE, exactShell), true, stride);
    }

    private static VoxelShell buildEllipsoid(SelectionSnapshot snap, int maxSurfaceBlocks) {
        int cx = snap.getPrimaryX();
        int cy = snap.getPrimaryY();
        int cz = snap.getPrimaryZ();
        double rx = snap.getRadiusX() + 0.5D;
        double ry = snap.getRadiusY() + 0.5D;
        double rz = snap.getRadiusZ() + 0.5D;
        if (rx <= 0 || ry <= 0 || rz <= 0) {
            return VoxelShell.EMPTY;
        }

        // Knud Thomsen surface area approximation (p = 1.6075)
        final double p = 1.6075D;
        double estSurface = 4.0D * Math.PI
            * Math.pow((Math.pow(rx * ry, p) + Math.pow(rx * rz, p) + Math.pow(ry * rz, p)) / 3.0D, 1.0D / p);
        int stride = chooseStride(estSurface, maxSurfaceBlocks);

        int maxDx = (int) Math.floor(rx);
        int maxDz = (int) Math.floor(rz);

        // Align grid to center so symmetric spheres stay perfectly symmetric at any stride
        int startX = cx - (maxDx / stride) * stride;
        int endX = cx + (maxDx / stride) * stride;
        int startZ = cz - (maxDz / stride) * stride;
        int endZ = cz + (maxDz / stride) * stride;

        Builder out = new Builder(Math.min(maxSurfaceBlocks, (int) Math.min(estSurface, 65536.0D)), maxSurfaceBlocks);
        int shellCount = 0;

        for (int x = startX; x <= endX; x += stride) {
            for (int z = startZ; z <= endZ; z += stride) {
                int maxDy = ellipsoidColMaxDy(x, z, cx, cz, rx, ry, rz, 1);
                if (maxDy < 0) {
                    continue;
                }
                int halfSpan = stride == 1 ? maxDy : (maxDy / stride) * stride;
                int yLow = cy - halfSpan;
                int yHigh = cy + halfSpan;

                // Compute neighbor column max heights so we ONLY visit exposed vertical side bands (zero interior
                // scanning!)
                int nNx = ellipsoidColMaxDy(x - stride, z, cx, cz, rx, ry, rz, stride);
                int nPx = ellipsoidColMaxDy(x + stride, z, cx, cz, rx, ry, rz, stride);
                int nNz = ellipsoidColMaxDy(x, z - stride, cx, cz, rx, ry, rz, stride);
                int nPz = ellipsoidColMaxDy(x, z + stride, cx, cz, rx, ry, rz, stride);

                int minNeighbor = Math.min(Math.min(nNx, nPx), Math.min(nNz, nPz));
                // Any y with |y - cy| > minNeighbor is exposed on at least one horizontal neighbor.
                // y == yLow is exposed on -Y; y == yHigh is exposed on +Y.
                for (int y = yLow; y <= yHigh; y += stride) {
                    int ady = Math.abs(y - cy);
                    if (ady <= minNeighbor && y != yLow && y != yHigh) {
                        // Skip the entire solid interior band in O(1), clamping so y == yHigh is never skipped.
                        if (stride == 1) {
                            int jumpTo = Math.min(yHigh, cy + minNeighbor + 1);
                            if (jumpTo > y) {
                                y = jumpTo - 1;
                                continue;
                            }
                        }
                        continue;
                    }

                    byte mask = 0;
                    if (y == yLow) mask |= FACE_NEG_Y;
                    if (y == yHigh) mask |= FACE_POS_Y;
                    if (ady > nNx) mask |= FACE_NEG_X;
                    if (ady > nPx) mask |= FACE_POS_X;
                    if (ady > nNz) mask |= FACE_NEG_Z;
                    if (ady > nPz) mask |= FACE_POS_Z;
                    if (mask != 0) {
                        shellCount++;
                        out.add(x, y, z, mask);
                    }
                }
            }
        }

        int totalEst = stride == 1 ? shellCount : (int) Math.min(Integer.MAX_VALUE, Math.round(estSurface));
        return out.finish(totalEst, stride > 1 || out.truncated, stride);
    }

    private static boolean insideEllipsoid(int dx, int dy, int dz, double rx, double ry, double rz) {
        double nx = dx / rx;
        double ny = dy / ry;
        double nz = dz / rz;
        return nx * nx + ny * ny + nz * nz <= 1.0D;
    }

    private static int ellipsoidColMaxDy(int x, int z, int cx, int cz, double rx, double ry, double rz, int stride) {
        int dx = x - cx;
        int dz = z - cz;
        double ux = dx / rx;
        double uz = dz / rz;
        double rem = 1.0D - ux * ux - uz * uz;
        if (rem < -1e-12D) {
            return -1;
        }
        int raw = rem > 0.0D ? (int) Math.floor(Math.sqrt(rem) * ry) : 0;
        while (raw >= 0 && !insideEllipsoid(dx, raw, dz, rx, ry, rz)) {
            raw--;
        }
        if (raw < 0) {
            return -1;
        }
        while (insideEllipsoid(dx, raw + 1, dz, rx, ry, rz)) {
            raw++;
        }
        return stride == 1 ? raw : (raw / stride) * stride;
    }

    private static VoxelShell buildCylinder(SelectionSnapshot snap, int maxSurfaceBlocks) {
        int cx = snap.getPrimaryX();
        int cz = snap.getPrimaryZ();
        int minY = snap.getMinY();
        int maxY = snap.getMaxY();
        double rx = snap.getRadiusX() + 0.5D;
        double rz = snap.getRadiusZ() + 0.5D;
        if (rx <= 0 || rz <= 0 || maxY < minY) {
            return VoxelShell.EMPTY;
        }

        long h = (long) maxY - minY + 1L;
        double circumference = Math.PI * (3.0D * (rx + rz) - Math.sqrt((3.0D * rx + rz) * (rx + 3.0D * rz)));
        double estSurface = circumference * h + 2.0D * Math.PI * rx * rz;
        int stride = chooseStride(estSurface, maxSurfaceBlocks);

        int maxDx = (int) Math.floor(rx);
        int maxDz = (int) Math.floor(rz);
        int startX = cx - (maxDx / stride) * stride;
        int endX = cx + (maxDx / stride) * stride;
        int startZ = cz - (maxDz / stride) * stride;
        int endZ = cz + (maxDz / stride) * stride;

        Builder out = new Builder(Math.min(maxSurfaceBlocks, (int) Math.min(estSurface, 65536.0D)), maxSurfaceBlocks);
        int shellCount = 0;

        for (int x = startX; x <= endX; x += stride) {
            for (int z = startZ; z <= endZ; z += stride) {
                if (!insideCyl2D(x, z, cx, cz, rx, rz)) {
                    continue;
                }
                byte sideMask = 0;
                if (!insideCyl2D(x - stride, z, cx, cz, rx, rz)) sideMask |= FACE_NEG_X;
                if (!insideCyl2D(x + stride, z, cx, cz, rx, rz)) sideMask |= FACE_POS_X;
                if (!insideCyl2D(x, z - stride, cx, cz, rx, rz)) sideMask |= FACE_NEG_Z;
                if (!insideCyl2D(x, z + stride, cx, cz, rx, rz)) sideMask |= FACE_POS_Z;

                if (sideMask == 0) {
                    shellCount++;
                    out.add(x, minY, z, minY == maxY ? (byte) (FACE_NEG_Y | FACE_POS_Y) : FACE_NEG_Y);
                    if (maxY > minY) {
                        shellCount++;
                        out.add(x, maxY, z, FACE_POS_Y);
                    }
                } else {
                    for (int y = minY; y <= maxY; y += stride) {
                        byte mask = sideMask;
                        if (y == minY) mask |= FACE_NEG_Y;
                        if (y + stride > maxY) mask |= FACE_POS_Y;
                        shellCount++;
                        out.add(x, y, z, mask);
                    }
                }
            }
        }

        int totalEst = stride == 1 ? shellCount : (int) Math.min(Integer.MAX_VALUE, Math.round(estSurface));
        return out.finish(totalEst, stride > 1 || out.truncated, stride);
    }

    private static boolean insideCyl2D(int x, int z, int cx, int cz, double rx, double rz) {
        double ux = (x - cx) / rx;
        double uz = (z - cz) / rz;
        return ux * ux + uz * uz <= 1.0D;
    }

    private static VoxelShell buildPoly2D(SelectionSnapshot snap, int maxSurfaceBlocks) {
        Region reg = snap.toRegion();
        if (!(reg instanceof Polygonal2DRegion)) {
            return VoxelShell.EMPTY;
        }
        Polygonal2DRegion poly = (Polygonal2DRegion) reg;
        int minX = poly.getMinimumPoint()
            .getBlockX();
        int maxX = poly.getMaximumPoint()
            .getBlockX();
        int minZ = poly.getMinimumPoint()
            .getBlockZ();
        int maxZ = poly.getMaximumPoint()
            .getBlockZ();
        int minY = poly.getMinimumY();
        int maxY = poly.getMaximumY();

        int w = maxX - minX + 1;
        int l = maxZ - minZ + 1;
        long h = (long) maxY - minY + 1L;
        if (w <= 0 || l <= 0 || h <= 0 || (long) w * l > 4000000L) {
            return VoxelShell.EMPTY;
        }

        boolean[] inside = new boolean[w * l];
        int capCells = 0;
        for (int z = 0; z < l; z++) {
            int rowBase = z * w;
            int wz = minZ + z;
            for (int x = 0; x < w; x++) {
                if (poly.contains(new Vector(minX + x, minY, wz))) {
                    inside[rowBase + x] = true;
                    capCells++;
                }
            }
        }
        if (capCells == 0) {
            return VoxelShell.EMPTY;
        }

        int perimeterCells = 0;
        for (int z = 0; z < l; z++) {
            int rowBase = z * w;
            for (int x = 0; x < w; x++) {
                if (!inside[rowBase + x]) {
                    continue;
                }
                if (x == 0 || !inside[rowBase + x - 1]
                    || x == w - 1
                    || !inside[rowBase + x + 1]
                    || z == 0
                    || !inside[rowBase - w + x]
                    || z == l - 1
                    || !inside[rowBase + w + x]) {
                    perimeterCells++;
                }
            }
        }
        double estSurface = (double) capCells * 2.0D + (double) perimeterCells * h;
        int stride = chooseStride(estSurface, maxSurfaceBlocks);

        Builder out = new Builder(Math.min(maxSurfaceBlocks, 8192), maxSurfaceBlocks);
        int shellCount = 0;
        for (int z = 0; z < l; z += stride) {
            int wz = minZ + z;
            int rowBase = z * w;
            for (int x = 0; x < w; x += stride) {
                if (!inside[rowBase + x]) {
                    continue;
                }
                int wx = minX + x;
                byte sideMask = 0;
                if (x - stride < 0 || !inside[rowBase + x - stride]) sideMask |= FACE_NEG_X;
                if (x + stride >= w || !inside[rowBase + x + stride]) sideMask |= FACE_POS_X;
                if (z - stride < 0 || !inside[rowBase - stride * w + x]) sideMask |= FACE_NEG_Z;
                if (z + stride >= l || !inside[rowBase + stride * w + x]) sideMask |= FACE_POS_Z;

                if (sideMask == 0) {
                    shellCount++;
                    out.add(wx, minY, wz, minY == maxY ? (byte) (FACE_NEG_Y | FACE_POS_Y) : FACE_NEG_Y);
                    if (maxY > minY) {
                        shellCount++;
                        out.add(wx, maxY, wz, FACE_POS_Y);
                    }
                } else {
                    for (int y = minY; y <= maxY; y += stride) {
                        byte mask = sideMask;
                        if (y == minY) mask |= FACE_NEG_Y;
                        if (y + stride > maxY) mask |= FACE_POS_Y;
                        shellCount++;
                        out.add(wx, y, wz, mask);
                    }
                }
            }
        }
        int totalEst = stride == 1 ? shellCount : (int) Math.min(Integer.MAX_VALUE, Math.round(estSurface));
        return out.finish(totalEst, stride > 1 || out.truncated, stride);
    }

    private static VoxelShell buildConvex(SelectionSnapshot snap, int maxSurfaceBlocks) {
        Region reg = snap.toRegion();
        if (!(reg instanceof ConvexPolyhedralRegion)) {
            return VoxelShell.EMPTY;
        }
        ConvexPolyhedralRegion convex = (ConvexPolyhedralRegion) reg;
        int minX = convex.getMinimumPoint()
            .getBlockX();
        int minY = convex.getMinimumPoint()
            .getBlockY();
        int minZ = convex.getMinimumPoint()
            .getBlockZ();
        int maxX = convex.getMaximumPoint()
            .getBlockX();
        int maxY = convex.getMaximumPoint()
            .getBlockY();
        int maxZ = convex.getMaximumPoint()
            .getBlockZ();

        long w = (long) maxX - minX + 1L;
        long h = (long) maxY - minY + 1L;
        long l = (long) maxZ - minZ + 1L;
        double estSurface = 2.0D * (w * h + w * l + h * l);
        int stride = chooseStride(estSurface, maxSurfaceBlocks);
        // Protect client FPS if a convex hull spans a gigantic volume
        long samples = ((w + stride - 1) / stride) * ((h + stride - 1) / stride) * ((l + stride - 1) / stride);
        while (samples > 2_000_000L && stride < 64) {
            stride <<= 1;
            samples = ((w + stride - 1) / stride) * ((h + stride - 1) / stride) * ((l + stride - 1) / stride);
        }

        Builder out = new Builder(Math.min(maxSurfaceBlocks, 8192), maxSurfaceBlocks);
        int shellCount = 0;
        for (int x = minX; x <= maxX; x += stride) {
            for (int y = minY; y <= maxY; y += stride) {
                for (int z = minZ; z <= maxZ; z += stride) {
                    if (!convex.contains(new Vector(x, y, z))) {
                        continue;
                    }
                    byte mask = 0;
                    if (!convex.contains(new Vector(x - stride, y, z))) mask |= FACE_NEG_X;
                    if (!convex.contains(new Vector(x + stride, y, z))) mask |= FACE_POS_X;
                    if (!convex.contains(new Vector(x, y - stride, z))) mask |= FACE_NEG_Y;
                    if (!convex.contains(new Vector(x, y + stride, z))) mask |= FACE_POS_Y;
                    if (!convex.contains(new Vector(x, y, z - stride))) mask |= FACE_NEG_Z;
                    if (!convex.contains(new Vector(x, y, z + stride))) mask |= FACE_POS_Z;
                    if (mask != 0) {
                        shellCount++;
                        out.add(x, y, z, mask);
                    }
                }
            }
        }
        return out.finish(shellCount, stride > 1 || out.truncated, stride);
    }

    private static final class Builder {

        private final int maxEntries;
        private int[] x;
        private int[] y;
        private int[] z;
        private byte[] faceMask;
        private int count;
        private boolean truncated;

        Builder(int initialCapacity, int maxEntries) {
            this.maxEntries = maxEntries;
            int cap = Math.max(16, Math.min(initialCapacity, maxEntries));
            this.x = new int[cap];
            this.y = new int[cap];
            this.z = new int[cap];
            this.faceMask = new byte[cap];
        }

        void add(int vx, int vy, int vz, byte mask) {
            if (mask == 0) {
                return;
            }
            if (count >= maxEntries) {
                truncated = true;
                return;
            }
            if (count == x.length) {
                int newCap = Math.min(maxEntries, x.length << 1);
                x = Arrays.copyOf(x, newCap);
                y = Arrays.copyOf(y, newCap);
                z = Arrays.copyOf(z, newCap);
                faceMask = Arrays.copyOf(faceMask, newCap);
            }
            x[count] = vx;
            y[count] = vy;
            z[count] = vz;
            faceMask[count] = mask;
            count++;
        }

        VoxelShell finish(int estimatedShellBlocks, boolean decimated, int stride) {
            if (count == 0) {
                return VoxelShell.EMPTY;
            }
            return new VoxelShell(
                count == x.length ? x : Arrays.copyOf(x, count),
                count == y.length ? y : Arrays.copyOf(y, count),
                count == z.length ? z : Arrays.copyOf(z, count),
                count == faceMask.length ? faceMask : Arrays.copyOf(faceMask, count),
                count,
                estimatedShellBlocks,
                decimated,
                stride);
        }
    }
}
