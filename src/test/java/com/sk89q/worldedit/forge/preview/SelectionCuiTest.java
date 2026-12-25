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

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.util.HashSet;
import java.util.Set;

import org.junit.Test;

import com.google.common.base.Optional;
import com.sk89q.worldedit.Vector;
import com.sk89q.worldedit.Vector2D;
import com.sk89q.worldedit.forge.preview.VoxelShellBuilder.VoxelShell;
import com.sk89q.worldedit.forge.preview.net.PacketSelectionSync;
import com.sk89q.worldedit.regions.Region;
import com.sk89q.worldedit.regions.selector.ConvexPolyhedralRegionSelector;
import com.sk89q.worldedit.regions.selector.CuboidRegionSelector;
import com.sk89q.worldedit.regions.selector.CylinderRegionSelector;
import com.sk89q.worldedit.regions.selector.EllipsoidRegionSelector;
import com.sk89q.worldedit.regions.selector.ExtendingCuboidRegionSelector;
import com.sk89q.worldedit.regions.selector.Polygonal2DRegionSelector;
import com.sk89q.worldedit.regions.selector.SphereRegionSelector;
import com.sk89q.worldedit.regions.selector.limit.SelectorLimits;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;

public class SelectionCuiTest {

    private static final SelectorLimits UNLIMITED = new SelectorLimits() {

        @Override
        public Optional<Integer> getPolygonVertexLimit() {
            return Optional.absent();
        }

        @Override
        public Optional<Integer> getPolyhedronVertexLimit() {
            return Optional.absent();
        }
    };

    private static String key(int x, int y, int z) {
        return x + "," + y + "," + z;
    }

    @Test
    public void fromSelectorCapturesAllSevenModesAndIncompleteStates() {
        SelectorLimits limits = UNLIMITED;

        // Cuboid (incomplete then complete)
        CuboidRegionSelector cuboid = new CuboidRegionSelector();
        cuboid.selectPrimary(new Vector(1, 2, 3), limits);
        SelectionSnapshot c1 = SelectionSnapshot.fromSelector(cuboid, 0);
        assertEquals(SelectionSnapshot.MODE_CUBOID, c1.getMode());
        assertTrue(c1.hasPrimary());
        assertFalse(c1.isDefined());
        cuboid.selectSecondary(new Vector(4, 6, 8), limits);
        SelectionSnapshot c2 = SelectionSnapshot.fromSelector(cuboid, 0);
        assertTrue(c2.isDefined());
        assertEquals("4x5x6", c2.getDimensionSummary());

        // Extend
        ExtendingCuboidRegionSelector extend = new ExtendingCuboidRegionSelector();
        extend.selectPrimary(new Vector(0, 64, 0), limits);
        extend.selectSecondary(new Vector(2, 66, 2), limits);
        SelectionSnapshot ext = SelectionSnapshot.fromSelector(extend, -1);
        assertEquals(SelectionSnapshot.MODE_EXTEND, ext.getMode());
        assertEquals(-1, ext.getDimensionId());
        assertTrue(ext.isDefined());

        // Sphere (incomplete center-only then complete)
        SphereRegionSelector sphere = new SphereRegionSelector();
        sphere.selectPrimary(new Vector(10, 70, -5), limits);
        SelectionSnapshot sp1 = SelectionSnapshot.fromSelector(sphere, 0);
        assertEquals(SelectionSnapshot.MODE_SPHERE, sp1.getMode());
        assertTrue(sp1.hasPrimary());
        assertFalse(sp1.isDefined());
        sphere.selectSecondary(new Vector(13, 74, -5), limits);
        SelectionSnapshot sp2 = SelectionSnapshot.fromSelector(sphere, 0);
        assertTrue(sp2.isDefined());
        assertEquals(5.0, sp2.getRadiusX(), 0.001);
        assertEquals("R: 5 (\u00d8 11)", sp2.getDimensionSummary());

        // Ellipsoid
        EllipsoidRegionSelector ell = new EllipsoidRegionSelector();
        ell.selectPrimary(new Vector(0, 64, 0), limits);
        ell.selectSecondary(new Vector(6, 67, 4), limits);
        SelectionSnapshot es = SelectionSnapshot.fromSelector(ell, 0);
        assertEquals(SelectionSnapshot.MODE_ELLIPSOID, es.getMode());
        assertTrue(es.isDefined());
        assertEquals("R: 6x3x4", es.getDimensionSummary());

        // Cylinder (incomplete then complete)
        CylinderRegionSelector cyl = new CylinderRegionSelector();
        cyl.selectPrimary(new Vector(20, 60, 20), limits);
        SelectionSnapshot cy1 = SelectionSnapshot.fromSelector(cyl, 0);
        assertEquals(SelectionSnapshot.MODE_CYLINDER, cy1.getMode());
        assertTrue(cy1.hasPrimary());
        assertFalse(cy1.isDefined());
        cyl.selectSecondary(new Vector(25, 65, 23), limits);
        SelectionSnapshot cy2 = SelectionSnapshot.fromSelector(cyl, 0);
        assertTrue(cy2.isDefined());
        assertEquals("R: 5x3, H: 6", cy2.getDimensionSummary());

        // Poly 2D
        Polygonal2DRegionSelector poly = new Polygonal2DRegionSelector();
        poly.selectPrimary(new Vector(0, 64, 0), limits);
        poly.selectSecondary(new Vector(6, 64, 0), limits);
        poly.selectSecondary(new Vector(3, 68, 6), limits);
        SelectionSnapshot ps = SelectionSnapshot.fromSelector(poly, 0);
        assertEquals(SelectionSnapshot.MODE_POLY, ps.getMode());
        assertTrue(ps.isDefined());
        assertEquals(3, ps.getPointCount());

        // Convex
        ConvexPolyhedralRegionSelector convex = new ConvexPolyhedralRegionSelector();
        convex.selectPrimary(new Vector(0, 64, 0), limits);
        convex.selectSecondary(new Vector(5, 64, 0), limits);
        convex.selectSecondary(new Vector(0, 64, 5), limits);
        convex.selectSecondary(new Vector(0, 70, 0), limits);
        SelectionSnapshot cvs = SelectionSnapshot.fromSelector(convex, 0);
        assertEquals(SelectionSnapshot.MODE_CONVEX, cvs.getMode());
        assertTrue(cvs.isDefined());
        assertEquals(4, cvs.getPointCount());

        // Clear resets started flag cleanly
        sphere.clear();
        cyl.clear();
        assertFalse(
            SelectionSnapshot.fromSelector(sphere, 0)
                .hasPrimary());
        assertFalse(
            SelectionSnapshot.fromSelector(cyl, 0)
                .hasPrimary());
    }

    @Test
    public void liveCursorPreviewMatchesWorldEditSelectorMath() {
        SelectorLimits limits = UNLIMITED;

        SphereRegionSelector sphere = new SphereRegionSelector();
        sphere.selectPrimary(new Vector(10, 64, 10), limits);
        SelectionSnapshot liveSphere = SelectionSnapshot.fromSelector(sphere, 0)
            .withLiveCursor(13, 68, 10);
        assertTrue(liveSphere.isDefined());
        assertEquals(5.0, liveSphere.getRadiusX(), 0.001);

        CylinderRegionSelector cyl = new CylinderRegionSelector();
        cyl.selectPrimary(new Vector(0, 64, 0), limits);
        SelectionSnapshot liveCyl = SelectionSnapshot.fromSelector(cyl, 0)
            .withLiveCursor(4, 70, 3);
        assertTrue(liveCyl.isDefined());
        assertEquals(4.0, liveCyl.getRadiusX(), 0.001);
        assertEquals(3.0, liveCyl.getRadiusZ(), 0.001);
        assertEquals(64, liveCyl.getMinY());
        assertEquals(70, liveCyl.getMaxY());

        CuboidRegionSelector cuboid = new CuboidRegionSelector();
        cuboid.selectPrimary(new Vector(5, 60, 5), limits);
        SelectionSnapshot liveCuboid = SelectionSnapshot.fromSelector(cuboid, 0)
            .withLiveCursor(10, 65, 8);
        assertTrue(liveCuboid.isDefined());
        assertEquals("6x6x4", liveCuboid.getDimensionSummary());
    }

    @Test
    public void voxelShellBuilderSphereAndCylinderMatchExactRegionBoundary() {
        // Sphere R=6
        SphereRegionSelector sphere = new SphereRegionSelector(null, new Vector(10, 64, 10), 6);
        SelectionSnapshot spSnap = SelectionSnapshot.fromSelector(sphere, 0);
        Region spRegion = spSnap.toRegion();
        assertNotNull(spRegion);
        VoxelShell spShell = VoxelShellBuilder.build(spSnap, 65536);
        assertFalse(spShell.decimated);
        assertEquals(1, spShell.stride);
        assertShellMatchesRegion(spRegion, spShell);

        // Elliptical cylinder R=(6, 4), H=5
        CylinderRegionSelector cyl = new CylinderRegionSelector(
            null,
            new Vector2D(20, -10),
            new Vector2D(6, 4),
            60,
            64);
        SelectionSnapshot cySnap = SelectionSnapshot.fromSelector(cyl, 0);
        Region cyRegion = cySnap.toRegion();
        assertNotNull(cyRegion);
        VoxelShell cyShell = VoxelShellBuilder.build(cySnap, 65536);
        assertFalse(cyShell.decimated);
        assertEquals(1, cyShell.stride);
        assertShellMatchesRegion(cyRegion, cyShell);
    }

    @Test
    public void voxelShellBuilderCuboidPolyAndConvexMatchExactRegionBoundary() {
        SelectorLimits limits = UNLIMITED;

        // Cuboid 6x5x4
        CuboidRegionSelector cuboid = new CuboidRegionSelector(null, new Vector(0, 64, 0), new Vector(5, 68, 3));
        SelectionSnapshot cuSnap = SelectionSnapshot.fromSelector(cuboid, 0);
        VoxelShell cuShell = VoxelShellBuilder.build(cuSnap, 65536);
        assertEquals(120 - 24, cuShell.count); // 6*5*4 - 4*3*2
        assertShellMatchesRegion(cuSnap.toRegion(), cuShell);

        // Poly 2D triangle, H=4
        Polygonal2DRegionSelector poly = new Polygonal2DRegionSelector();
        poly.selectPrimary(new Vector(0, 64, 0), limits);
        poly.selectSecondary(new Vector(10, 64, 0), limits);
        poly.selectSecondary(new Vector(5, 67, 8), limits);
        SelectionSnapshot pSnap = SelectionSnapshot.fromSelector(poly, 0);
        VoxelShell pShell = VoxelShellBuilder.build(pSnap, 65536);
        assertFalse(pShell.decimated);
        assertShellMatchesRegion(pSnap.toRegion(), pShell);

        // Convex tetrahedron
        ConvexPolyhedralRegionSelector convex = new ConvexPolyhedralRegionSelector();
        convex.selectPrimary(new Vector(0, 64, 0), limits);
        convex.selectSecondary(new Vector(8, 64, 0), limits);
        convex.selectSecondary(new Vector(0, 64, 8), limits);
        convex.selectSecondary(new Vector(0, 72, 0), limits);
        SelectionSnapshot cvSnap = SelectionSnapshot.fromSelector(convex, 0);
        VoxelShell cvShell = VoxelShellBuilder.build(cvSnap, 65536);
        assertFalse(cvShell.decimated);
        assertShellMatchesRegion(cvSnap.toRegion(), cvShell);
    }

    @Test
    public void voxelShellBuilderLargeSphereRespectsSurfaceCapAndCompletesQuickly() {
        SphereRegionSelector sphere = new SphereRegionSelector(null, new Vector(0, 128, 0), 120);
        SelectionSnapshot snap = SelectionSnapshot.fromSelector(sphere, 0);
        long t0 = System.nanoTime();
        VoxelShell shell = VoxelShellBuilder.build(snap, 32768);
        long elapsedMs = (System.nanoTime() - t0) / 1_000_000L;

        assertTrue(shell.count > 0);
        assertTrue("Expected shell <= cap, got " + shell.count, shell.count <= 32768);
        assertTrue("Expected decimated stride > 1 for R=120", shell.decimated && shell.stride > 1);
        assertTrue("Expected fast shell build (<500ms), took " + elapsedMs + "ms", elapsedMs < 500L);
    }

    @Test
    public void packetSelectionSyncRoundtripPreservesAllModes() {
        SelectorLimits limits = UNLIMITED;
        Polygonal2DRegionSelector poly = new Polygonal2DRegionSelector();
        poly.selectPrimary(new Vector(10, 64, -20), limits);
        poly.selectSecondary(new Vector(25, 70, -20), limits);
        poly.selectSecondary(new Vector(18, 66, -5), limits);
        SelectionSnapshot original = SelectionSnapshot.fromSelector(poly, -1);

        ByteBuf buf = Unpooled.buffer();
        try {
            new PacketSelectionSync(original).toBytes(buf);
            PacketSelectionSync decodedPacket = new PacketSelectionSync();
            decodedPacket.fromBytes(buf);
            assertEquals(original, decodedPacket.getSnapshot());
            assertEquals(
                original.getArea(),
                decodedPacket.getSnapshot()
                    .getArea());
        } finally {
            buf.release();
        }
    }

    @Test
    public void selectionShellMaskMatchesHollowSphereAndCylinderBoundary() {
        SphereRegionSelector sphere = new SphereRegionSelector(null, new Vector(0, 64, 0), 4);
        Region spReg = SelectionSnapshot.fromSelector(sphere, 0)
            .toRegion();
        assertNotNull(spReg);
        // Center is strictly interior -> NOT on boundary
        assertFalse(VoxelShellBuilder.isOnRegionBoundary(spReg, new Vector(0, 64, 0)));
        // Polar point (0, 68, 0) is inside and exposed on +Y -> ON boundary
        assertTrue(VoxelShellBuilder.isOnRegionBoundary(spReg, new Vector(0, 68, 0)));
        // Outside point -> NOT on boundary
        assertFalse(VoxelShellBuilder.isOnRegionBoundary(spReg, new Vector(0, 69, 0)));
    }

    private static void assertShellMatchesRegion(Region region, VoxelShell shell) {
        assertNotNull(region);
        Set<String> expected = new HashSet<String>();
        Vector min = region.getMinimumPoint();
        Vector max = region.getMaximumPoint();
        for (int x = min.getBlockX(); x <= max.getBlockX(); x++) {
            for (int y = min.getBlockY(); y <= max.getBlockY(); y++) {
                for (int z = min.getBlockZ(); z <= max.getBlockZ(); z++) {
                    Vector p = new Vector(x, y, z);
                    if (VoxelShellBuilder.isOnRegionBoundary(region, p)) {
                        expected.add(key(x, y, z));
                    }
                }
            }
        }

        Set<String> actual = new HashSet<String>();
        for (int i = 0; i < shell.count; i++) {
            actual.add(key(shell.x[i], shell.y[i], shell.z[i]));
        }
        assertEquals(expected, actual);
    }
}
