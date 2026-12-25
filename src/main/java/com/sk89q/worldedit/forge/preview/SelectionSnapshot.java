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
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Objects;

import javax.annotation.Nullable;

import com.sk89q.worldedit.BlockVector;
import com.sk89q.worldedit.BlockVector2D;
import com.sk89q.worldedit.IncompleteRegionException;
import com.sk89q.worldedit.Vector;
import com.sk89q.worldedit.Vector2D;
import com.sk89q.worldedit.regions.ConvexPolyhedralRegion;
import com.sk89q.worldedit.regions.CuboidRegion;
import com.sk89q.worldedit.regions.CylinderRegion;
import com.sk89q.worldedit.regions.EllipsoidRegion;
import com.sk89q.worldedit.regions.Polygonal2DRegion;
import com.sk89q.worldedit.regions.Region;
import com.sk89q.worldedit.regions.RegionSelector;
import com.sk89q.worldedit.regions.selector.ConvexPolyhedralRegionSelector;
import com.sk89q.worldedit.regions.selector.CuboidRegionSelector;
import com.sk89q.worldedit.regions.selector.CylinderRegionSelector;
import com.sk89q.worldedit.regions.selector.EllipsoidRegionSelector;
import com.sk89q.worldedit.regions.selector.ExtendingCuboidRegionSelector;
import com.sk89q.worldedit.regions.selector.Polygonal2DRegionSelector;
import com.sk89q.worldedit.regions.selector.SphereRegionSelector;
import com.sk89q.worldedit.world.World;

/**
 * Immutable, platform-agnostic snapshot of a player's active WorldEdit region selector for native 3D blocky voxel
 * rendering and live cursor preview.
 *
 * <p>
 * Safe on dedicated servers (zero client or OpenGL imports).
 * </p>
 */
public final class SelectionSnapshot {

    public static final byte MODE_CUBOID = 0;
    public static final byte MODE_EXTEND = 1;
    public static final byte MODE_SPHERE = 2;
    public static final byte MODE_ELLIPSOID = 3;
    public static final byte MODE_CYLINDER = 4;
    public static final byte MODE_POLY = 5;
    public static final byte MODE_CONVEX = 6;

    public static final int MAX_SYNC_POINTS = 256;

    private static final int[] EMPTY_INTS = new int[0];

    private final int dimensionId;
    private final byte mode;
    private final boolean hasPrimary;
    private final boolean defined;
    private final int primaryX;
    private final int primaryY;
    private final int primaryZ;
    private final boolean hasSecondary;
    private final int secondaryX;
    private final int secondaryY;
    private final int secondaryZ;
    private final double radiusX;
    private final double radiusY;
    private final double radiusZ;
    private final int minY;
    private final int maxY;
    private final int[] pointsX;
    private final int[] pointsY;
    private final int[] pointsZ;
    private final int area;

    public SelectionSnapshot(int dimensionId, byte mode, boolean hasPrimary, boolean defined, int primaryX,
        int primaryY, int primaryZ, boolean hasSecondary, int secondaryX, int secondaryY, int secondaryZ,
        double radiusX, double radiusY, double radiusZ, int minY, int maxY, @Nullable int[] pointsX,
        @Nullable int[] pointsY, @Nullable int[] pointsZ, int area) {
        this.dimensionId = dimensionId;
        this.mode = mode;
        this.hasPrimary = hasPrimary;
        this.defined = defined;
        this.primaryX = primaryX;
        this.primaryY = primaryY;
        this.primaryZ = primaryZ;
        this.hasSecondary = hasSecondary;
        this.secondaryX = secondaryX;
        this.secondaryY = secondaryY;
        this.secondaryZ = secondaryZ;
        this.radiusX = radiusX;
        this.radiusY = radiusY;
        this.radiusZ = radiusZ;
        this.minY = minY;
        this.maxY = maxY;
        this.pointsX = pointsX != null ? pointsX.clone() : EMPTY_INTS;
        this.pointsY = pointsY != null ? pointsY.clone() : EMPTY_INTS;
        this.pointsZ = pointsZ != null ? pointsZ.clone() : EMPTY_INTS;
        this.area = area;
    }

    public static SelectionSnapshot empty(int dimensionId, byte mode) {
        return new SelectionSnapshot(
            dimensionId,
            mode,
            false,
            false,
            0,
            0,
            0,
            false,
            0,
            0,
            0,
            0,
            0,
            0,
            0,
            0,
            EMPTY_INTS,
            EMPTY_INTS,
            EMPTY_INTS,
            0);
    }

    public static SelectionSnapshot fromSelector(@Nullable RegionSelector selector, int dimensionId) {
        if (selector == null) {
            return empty(dimensionId, MODE_CUBOID);
        }

        if (selector instanceof SphereRegionSelector) {
            SphereRegionSelector s = (SphereRegionSelector) selector;
            EllipsoidRegion reg = s.getIncompleteRegion();
            boolean hasPrimary = s.isStarted();
            boolean defined = s.isDefined();
            Vector c = reg.getCenter();
            Vector r = reg.getRadius();
            return new SelectionSnapshot(
                dimensionId,
                MODE_SPHERE,
                hasPrimary,
                defined,
                c.getBlockX(),
                c.getBlockY(),
                c.getBlockZ(),
                false,
                0,
                0,
                0,
                r.getX(),
                r.getY(),
                r.getZ(),
                reg.getMinimumPoint()
                    .getBlockY(),
                reg.getMaximumPoint()
                    .getBlockY(),
                EMPTY_INTS,
                EMPTY_INTS,
                EMPTY_INTS,
                defined ? reg.getArea() : 0);
        }

        if (selector instanceof EllipsoidRegionSelector) {
            EllipsoidRegionSelector s = (EllipsoidRegionSelector) selector;
            EllipsoidRegion reg = s.getIncompleteRegion();
            boolean hasPrimary = s.isStarted();
            boolean defined = s.isDefined();
            Vector c = reg.getCenter();
            Vector r = reg.getRadius();
            return new SelectionSnapshot(
                dimensionId,
                MODE_ELLIPSOID,
                hasPrimary,
                defined,
                c.getBlockX(),
                c.getBlockY(),
                c.getBlockZ(),
                false,
                0,
                0,
                0,
                r.getX(),
                r.getY(),
                r.getZ(),
                reg.getMinimumPoint()
                    .getBlockY(),
                reg.getMaximumPoint()
                    .getBlockY(),
                EMPTY_INTS,
                EMPTY_INTS,
                EMPTY_INTS,
                defined ? reg.getArea() : 0);
        }

        if (selector instanceof CylinderRegionSelector) {
            CylinderRegionSelector s = (CylinderRegionSelector) selector;
            CylinderRegion reg = s.getIncompleteRegion();
            boolean hasPrimary = s.isStarted();
            boolean defined = s.isDefined();
            Vector c = reg.getCenter();
            Vector2D r = reg.getRadius();
            return new SelectionSnapshot(
                dimensionId,
                MODE_CYLINDER,
                hasPrimary,
                defined,
                c.getBlockX(),
                reg.getMinimumY(),
                c.getBlockZ(),
                false,
                0,
                0,
                0,
                r.getX(),
                0,
                r.getZ(),
                reg.getMinimumY(),
                reg.getMaximumY(),
                EMPTY_INTS,
                EMPTY_INTS,
                EMPTY_INTS,
                defined ? reg.getArea() : 0);
        }

        if (selector instanceof Polygonal2DRegionSelector) {
            Polygonal2DRegionSelector s = (Polygonal2DRegionSelector) selector;
            Polygonal2DRegion reg = s.getIncompleteRegion();
            List<BlockVector2D> pts = reg.getPoints();
            int count = Math.min(pts.size(), MAX_SYNC_POINTS);
            int[] px = new int[count];
            int[] py = new int[count];
            int[] pz = new int[count];
            int lowY = reg.getMinimumY();
            int highY = reg.getMaximumY();
            for (int i = 0; i < count; i++) {
                BlockVector2D pt = pts.get(i);
                px[i] = pt.getBlockX();
                py[i] = lowY;
                pz[i] = pt.getBlockZ();
            }
            boolean hasPrimary = count > 0;
            boolean defined = s.isDefined();
            return new SelectionSnapshot(
                dimensionId,
                MODE_POLY,
                hasPrimary,
                defined,
                hasPrimary ? px[0] : 0,
                lowY,
                hasPrimary ? pz[0] : 0,
                false,
                0,
                0,
                0,
                0,
                0,
                0,
                lowY,
                highY,
                px,
                py,
                pz,
                defined ? reg.getArea() : 0);
        }

        if (selector instanceof ConvexPolyhedralRegionSelector) {
            ConvexPolyhedralRegionSelector s = (ConvexPolyhedralRegionSelector) selector;
            ConvexPolyhedralRegion reg = (ConvexPolyhedralRegion) s.getIncompleteRegion();
            Collection<Vector> verts = reg.getVertices();
            int count = Math.min(verts.size(), MAX_SYNC_POINTS);
            int[] px = new int[count];
            int[] py = new int[count];
            int[] pz = new int[count];
            int idx = 0;
            for (Vector v : verts) {
                if (idx >= count) {
                    break;
                }
                px[idx] = v.getBlockX();
                py[idx] = v.getBlockY();
                pz[idx] = v.getBlockZ();
                idx++;
            }
            boolean hasPrimary = count > 0;
            int pX = hasPrimary ? px[0] : 0;
            int pY = hasPrimary ? py[0] : 0;
            int pZ = hasPrimary ? pz[0] : 0;
            try {
                BlockVector pos1 = s.getPrimaryPosition();
                if (pos1 != null) {
                    pX = pos1.getBlockX();
                    pY = pos1.getBlockY();
                    pZ = pos1.getBlockZ();
                }
            } catch (IncompleteRegionException ignored) {}
            boolean defined = s.isDefined();
            return new SelectionSnapshot(
                dimensionId,
                MODE_CONVEX,
                hasPrimary,
                defined,
                pX,
                pY,
                pZ,
                false,
                0,
                0,
                0,
                0,
                0,
                0,
                defined ? reg.getMinimumPoint()
                    .getBlockY() : pY,
                defined ? reg.getMaximumPoint()
                    .getBlockY() : pY,
                px,
                py,
                pz,
                defined ? reg.getArea() : 0);
        }

        byte mode = (selector instanceof ExtendingCuboidRegionSelector) ? MODE_EXTEND : MODE_CUBOID;
        if (selector instanceof CuboidRegionSelector) {
            CuboidRegionSelector s = (CuboidRegionSelector) selector;
            BlockVector p1 = s.getPosition1();
            BlockVector p2 = s.getPosition2();
            boolean hasP1 = p1 != null;
            boolean hasP2 = p2 != null;
            boolean defined = hasP1 && hasP2;
            int lowY = defined ? Math.min(p1.getBlockY(), p2.getBlockY()) : (hasP1 ? p1.getBlockY() : 0);
            int highY = defined ? Math.max(p1.getBlockY(), p2.getBlockY()) : (hasP1 ? p1.getBlockY() : 0);
            return new SelectionSnapshot(
                dimensionId,
                mode,
                hasP1,
                defined,
                hasP1 ? p1.getBlockX() : 0,
                hasP1 ? p1.getBlockY() : 0,
                hasP1 ? p1.getBlockZ() : 0,
                hasP2,
                hasP2 ? p2.getBlockX() : 0,
                hasP2 ? p2.getBlockY() : 0,
                hasP2 ? p2.getBlockZ() : 0,
                0,
                0,
                0,
                lowY,
                highY,
                EMPTY_INTS,
                EMPTY_INTS,
                EMPTY_INTS,
                defined ? s.getArea() : 0);
        }

        return empty(dimensionId, mode);
    }

    /**
     * Produces a preview snapshot incorporating the player's current cursor block as the tentative next click.
     */
    public SelectionSnapshot withLiveCursor(int cx, int cy, int cz) {
        if (!hasPrimary) {
            return this;
        }
        switch (mode) {
            case MODE_CUBOID: {
                int lowY = Math.min(primaryY, cy);
                int highY = Math.max(primaryY, cy);
                SelectionSnapshot snap = new SelectionSnapshot(
                    dimensionId,
                    mode,
                    true,
                    true,
                    primaryX,
                    primaryY,
                    primaryZ,
                    true,
                    cx,
                    cy,
                    cz,
                    0,
                    0,
                    0,
                    lowY,
                    highY,
                    EMPTY_INTS,
                    EMPTY_INTS,
                    EMPTY_INTS,
                    0);
                return snap.withComputedArea();
            }
            case MODE_EXTEND: {
                int minX = Math.min(primaryX, cx);
                int minYv = Math.min(primaryY, cy);
                int minZ = Math.min(primaryZ, cz);
                int maxX = Math.max(primaryX, cx);
                int maxYv = Math.max(primaryY, cy);
                int maxZ = Math.max(primaryZ, cz);
                if (hasSecondary) {
                    minX = Math.min(minX, secondaryX);
                    minYv = Math.min(minYv, secondaryY);
                    minZ = Math.min(minZ, secondaryZ);
                    maxX = Math.max(maxX, secondaryX);
                    maxYv = Math.max(maxYv, secondaryY);
                    maxZ = Math.max(maxZ, secondaryZ);
                }
                SelectionSnapshot snap = new SelectionSnapshot(
                    dimensionId,
                    mode,
                    true,
                    true,
                    minX,
                    minYv,
                    minZ,
                    true,
                    maxX,
                    maxYv,
                    maxZ,
                    0,
                    0,
                    0,
                    minYv,
                    maxYv,
                    EMPTY_INTS,
                    EMPTY_INTS,
                    EMPTY_INTS,
                    0);
                return snap.withComputedArea();
            }
            case MODE_SPHERE: {
                double dx = cx - primaryX;
                double dy = cy - primaryY;
                double dz = cz - primaryZ;
                double r = Math.ceil(Math.sqrt(dx * dx + dy * dy + dz * dz));
                boolean isDef = r > 0;
                SelectionSnapshot snap = new SelectionSnapshot(
                    dimensionId,
                    mode,
                    true,
                    isDef,
                    primaryX,
                    primaryY,
                    primaryZ,
                    true,
                    cx,
                    cy,
                    cz,
                    r,
                    r,
                    r,
                    (int) Math.floor(primaryY - r),
                    (int) Math.ceil(primaryY + r),
                    EMPTY_INTS,
                    EMPTY_INTS,
                    EMPTY_INTS,
                    0);
                return snap.withComputedArea();
            }
            case MODE_ELLIPSOID: {
                double rx = Math.max(defined ? radiusX : 0, Math.abs(cx - primaryX));
                double ry = Math.max(defined ? radiusY : 0, Math.abs(cy - primaryY));
                double rz = Math.max(defined ? radiusZ : 0, Math.abs(cz - primaryZ));
                boolean isDef = (rx * rx + ry * ry + rz * rz) > 0;
                SelectionSnapshot snap = new SelectionSnapshot(
                    dimensionId,
                    mode,
                    true,
                    isDef,
                    primaryX,
                    primaryY,
                    primaryZ,
                    true,
                    cx,
                    cy,
                    cz,
                    rx,
                    ry,
                    rz,
                    (int) Math.floor(primaryY - ry),
                    (int) Math.ceil(primaryY + ry),
                    EMPTY_INTS,
                    EMPTY_INTS,
                    EMPTY_INTS,
                    0);
                return snap.withComputedArea();
            }
            case MODE_CYLINDER: {
                double rx = Math.max(defined ? radiusX : 0, Math.abs(cx - primaryX));
                double rz = Math.max(defined ? radiusZ : 0, Math.abs(cz - primaryZ));
                int newMinY = Math.min(minY, cy);
                int newMaxY = Math.max(maxY, cy);
                boolean isDef = rx > 0 || rz > 0;
                SelectionSnapshot snap = new SelectionSnapshot(
                    dimensionId,
                    mode,
                    true,
                    isDef,
                    primaryX,
                    newMinY,
                    primaryZ,
                    true,
                    cx,
                    cy,
                    cz,
                    rx,
                    0,
                    rz,
                    newMinY,
                    newMaxY,
                    EMPTY_INTS,
                    EMPTY_INTS,
                    EMPTY_INTS,
                    0);
                return snap.withComputedArea();
            }
            case MODE_POLY: {
                int len = pointsX.length;
                if (len > 0 && pointsX[len - 1] == cx && pointsZ[len - 1] == cz) {
                    return this;
                }
                if (len >= MAX_SYNC_POINTS) {
                    return this;
                }
                int[] nx = Arrays.copyOf(pointsX, len + 1);
                int[] ny = Arrays.copyOf(pointsY, len + 1);
                int[] nz = Arrays.copyOf(pointsZ, len + 1);
                nx[len] = cx;
                ny[len] = cy;
                nz[len] = cz;
                int newMinY = len > 0 ? Math.min(minY, cy) : cy;
                int newMaxY = len > 0 ? Math.max(maxY, cy) : cy;
                boolean isDef = (len + 1) >= 3;
                SelectionSnapshot snap = new SelectionSnapshot(
                    dimensionId,
                    mode,
                    true,
                    isDef,
                    primaryX,
                    newMinY,
                    primaryZ,
                    true,
                    cx,
                    cy,
                    cz,
                    0,
                    0,
                    0,
                    newMinY,
                    newMaxY,
                    nx,
                    ny,
                    nz,
                    0);
                return snap.withComputedArea();
            }
            case MODE_CONVEX: {
                int len = pointsX.length;
                for (int i = 0; i < len; i++) {
                    if (pointsX[i] == cx && pointsY[i] == cy && pointsZ[i] == cz) {
                        return this;
                    }
                }
                if (len >= MAX_SYNC_POINTS) {
                    return this;
                }
                int[] nx = Arrays.copyOf(pointsX, len + 1);
                int[] ny = Arrays.copyOf(pointsY, len + 1);
                int[] nz = Arrays.copyOf(pointsZ, len + 1);
                nx[len] = cx;
                ny[len] = cy;
                nz[len] = cz;
                int newMinY = len > 0 ? Math.min(minY, cy) : cy;
                int newMaxY = len > 0 ? Math.max(maxY, cy) : cy;
                SelectionSnapshot provisional = new SelectionSnapshot(
                    dimensionId,
                    mode,
                    true,
                    (len + 1) >= 4,
                    primaryX,
                    primaryY,
                    primaryZ,
                    true,
                    cx,
                    cy,
                    cz,
                    0,
                    0,
                    0,
                    newMinY,
                    newMaxY,
                    nx,
                    ny,
                    nz,
                    0);
                Region reg = provisional.toRegion();
                boolean isDef = reg instanceof ConvexPolyhedralRegion && ((ConvexPolyhedralRegion) reg).isDefined();
                return new SelectionSnapshot(
                    dimensionId,
                    mode,
                    true,
                    isDef,
                    primaryX,
                    primaryY,
                    primaryZ,
                    true,
                    cx,
                    cy,
                    cz,
                    0,
                    0,
                    0,
                    newMinY,
                    newMaxY,
                    nx,
                    ny,
                    nz,
                    isDef ? reg.getArea() : 0);
            }
            default:
                return this;
        }
    }

    private SelectionSnapshot withComputedArea() {
        return new SelectionSnapshot(
            dimensionId,
            mode,
            hasPrimary,
            defined,
            primaryX,
            primaryY,
            primaryZ,
            hasSecondary,
            secondaryX,
            secondaryY,
            secondaryZ,
            radiusX,
            radiusY,
            radiusZ,
            minY,
            maxY,
            pointsX,
            pointsY,
            pointsZ,
            computeEstimatedArea());
    }

    @Nullable
    public Region toRegion() {
        if (!defined) {
            return null;
        }
        switch (mode) {
            case MODE_CUBOID:
            case MODE_EXTEND:
                return new CuboidRegion(
                    new Vector(primaryX, primaryY, primaryZ),
                    new Vector(secondaryX, secondaryY, secondaryZ));
            case MODE_SPHERE:
            case MODE_ELLIPSOID:
                return new EllipsoidRegion(
                    new Vector(primaryX, primaryY, primaryZ),
                    new Vector(radiusX, radiusY, radiusZ));
            case MODE_CYLINDER:
                return new CylinderRegion(
                    new Vector(primaryX, minY, primaryZ),
                    new Vector2D(radiusX, radiusZ),
                    minY,
                    maxY);
            case MODE_POLY: {
                if (pointsX.length < 3) {
                    return null;
                }
                List<BlockVector2D> pts = new ArrayList<BlockVector2D>(pointsX.length);
                for (int i = 0; i < pointsX.length; i++) {
                    pts.add(new BlockVector2D(pointsX[i], pointsZ[i]));
                }
                return new Polygonal2DRegion(null, pts, minY, maxY);
            }
            case MODE_CONVEX: {
                if (pointsX.length < 3) {
                    return null;
                }
                ConvexPolyhedralRegion reg = new ConvexPolyhedralRegion((World) null);
                for (int i = 0; i < pointsX.length; i++) {
                    reg.addVertex(new Vector(pointsX[i], pointsY[i], pointsZ[i]));
                }
                return reg.isDefined() ? reg : null;
            }
            default:
                return null;
        }
    }

    public int computeEstimatedArea() {
        if (!defined) {
            return 0;
        }
        switch (mode) {
            case MODE_CUBOID:
            case MODE_EXTEND: {
                long dx = (long) Math.abs(secondaryX - primaryX) + 1L;
                long dy = (long) Math.abs(secondaryY - primaryY) + 1L;
                long dz = (long) Math.abs(secondaryZ - primaryZ) + 1L;
                long vol = dx * dy * dz;
                return vol > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) vol;
            }
            case MODE_SPHERE:
            case MODE_ELLIPSOID: {
                double rx = radiusX + 0.5;
                double ry = radiusY + 0.5;
                double rz = radiusZ + 0.5;
                double vol = (4.0 / 3.0) * Math.PI * rx * ry * rz;
                return vol > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) Math.round(vol);
            }
            case MODE_CYLINDER: {
                double rx = radiusX + 0.5;
                double rz = radiusZ + 0.5;
                long h = (long) (maxY - minY) + 1L;
                double vol = Math.PI * rx * rz * h;
                return vol > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) Math.round(vol);
            }
            case MODE_POLY:
            case MODE_CONVEX: {
                Region reg = toRegion();
                return reg != null ? reg.getArea() : 0;
            }
            default:
                return 0;
        }
    }

    public String getModeName() {
        return getModeName(mode);
    }

    public static String getModeName(byte mode) {
        switch (mode) {
            case MODE_CUBOID:
                return "Cuboid";
            case MODE_EXTEND:
                return "Extend";
            case MODE_SPHERE:
                return "Sphere";
            case MODE_ELLIPSOID:
                return "Ellipsoid";
            case MODE_CYLINDER:
                return "Cylinder";
            case MODE_POLY:
                return "Poly 2D";
            case MODE_CONVEX:
                return "Convex";
            default:
                return "Cuboid";
        }
    }

    public static String getModeCommandName(byte mode) {
        switch (mode) {
            case MODE_CUBOID:
                return "cuboid";
            case MODE_EXTEND:
                return "extend";
            case MODE_SPHERE:
                return "sphere";
            case MODE_ELLIPSOID:
                return "ellipsoid";
            case MODE_CYLINDER:
                return "cyl";
            case MODE_POLY:
                return "poly";
            case MODE_CONVEX:
                return "convex";
            default:
                return "cuboid";
        }
    }

    public String getDimensionSummary() {
        if (!hasPrimary) {
            return "No selection";
        }
        switch (mode) {
            case MODE_CUBOID:
            case MODE_EXTEND:
                if (!defined) {
                    return "Pos1: " + primaryX + "," + primaryY + "," + primaryZ;
                }
                return (Math.abs(secondaryX - primaryX) + 1) + "x"
                    + (Math.abs(secondaryY - primaryY) + 1)
                    + "x"
                    + (Math.abs(secondaryZ - primaryZ) + 1);
            case MODE_SPHERE: {
                int r = (int) Math.round(radiusX);
                if (!defined) {
                    return "Center: " + primaryX + "," + primaryY + "," + primaryZ;
                }
                return "R: " + r + " (\u00d8 " + (r * 2 + 1) + ")";
            }
            case MODE_ELLIPSOID:
                if (!defined) {
                    return "Center: " + primaryX + "," + primaryY + "," + primaryZ;
                }
                return "R: " + (int) Math.round(radiusX)
                    + "x"
                    + (int) Math.round(radiusY)
                    + "x"
                    + (int) Math.round(radiusZ);
            case MODE_CYLINDER:
                if (!defined) {
                    return "Center: " + primaryX + "," + minY + "," + primaryZ;
                }
                return "R: " + (int) Math.round(radiusX)
                    + "x"
                    + (int) Math.round(radiusZ)
                    + ", H: "
                    + (maxY - minY + 1);
            case MODE_POLY:
                return pointsX.length + " pts, H: " + Math.max(1, maxY - minY + 1);
            case MODE_CONVEX:
                return pointsX.length + " verts";
            default:
                return "";
        }
    }

    public int getDimensionId() {
        return dimensionId;
    }

    public byte getMode() {
        return mode;
    }

    public boolean hasPrimary() {
        return hasPrimary;
    }

    public boolean isDefined() {
        return defined;
    }

    public int getPrimaryX() {
        return primaryX;
    }

    public int getPrimaryY() {
        return primaryY;
    }

    public int getPrimaryZ() {
        return primaryZ;
    }

    public boolean hasSecondary() {
        return hasSecondary;
    }

    public int getSecondaryX() {
        return secondaryX;
    }

    public int getSecondaryY() {
        return secondaryY;
    }

    public int getSecondaryZ() {
        return secondaryZ;
    }

    public double getRadiusX() {
        return radiusX;
    }

    public double getRadiusY() {
        return radiusY;
    }

    public double getRadiusZ() {
        return radiusZ;
    }

    public int getMinY() {
        return minY;
    }

    public int getMaxY() {
        return maxY;
    }

    public int getPointCount() {
        return pointsX.length;
    }

    public int getPointX(int index) {
        return pointsX[index];
    }

    public int getPointY(int index) {
        return pointsY[index];
    }

    public int getPointZ(int index) {
        return pointsZ[index];
    }

    public int[] copyPointsX() {
        return pointsX.clone();
    }

    public int[] copyPointsY() {
        return pointsY.clone();
    }

    public int[] copyPointsZ() {
        return pointsZ.clone();
    }

    public int getArea() {
        return area;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof SelectionSnapshot)) return false;
        SelectionSnapshot that = (SelectionSnapshot) o;
        return dimensionId == that.dimensionId && mode == that.mode
            && hasPrimary == that.hasPrimary
            && defined == that.defined
            && primaryX == that.primaryX
            && primaryY == that.primaryY
            && primaryZ == that.primaryZ
            && hasSecondary == that.hasSecondary
            && secondaryX == that.secondaryX
            && secondaryY == that.secondaryY
            && secondaryZ == that.secondaryZ
            && Double.compare(that.radiusX, radiusX) == 0
            && Double.compare(that.radiusY, radiusY) == 0
            && Double.compare(that.radiusZ, radiusZ) == 0
            && minY == that.minY
            && maxY == that.maxY
            && Arrays.equals(pointsX, that.pointsX)
            && Arrays.equals(pointsY, that.pointsY)
            && Arrays.equals(pointsZ, that.pointsZ);
    }

    @Override
    public int hashCode() {
        int result = Objects.hash(
            dimensionId,
            mode,
            hasPrimary,
            defined,
            primaryX,
            primaryY,
            primaryZ,
            hasSecondary,
            secondaryX,
            secondaryY,
            secondaryZ,
            radiusX,
            radiusY,
            radiusZ,
            minY,
            maxY);
        result = 31 * result + Arrays.hashCode(pointsX);
        result = 31 * result + Arrays.hashCode(pointsY);
        result = 31 * result + Arrays.hashCode(pointsZ);
        return result;
    }
}
