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
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.mock;

import java.util.Arrays;

import org.junit.Test;

import com.sk89q.worldedit.Vector;
import com.sk89q.worldedit.blocks.BaseBlock;
import com.sk89q.worldedit.blocks.BlockID;
import com.sk89q.worldedit.command.tool.BrushTool;
import com.sk89q.worldedit.command.tool.DistanceWand;
import com.sk89q.worldedit.command.tool.LongRangeBuildTool;
import com.sk89q.worldedit.command.tool.brush.ButcherBrush;
import com.sk89q.worldedit.command.tool.brush.ClipboardBrush;
import com.sk89q.worldedit.command.tool.brush.CylinderBrush;
import com.sk89q.worldedit.command.tool.brush.GravityBrush;
import com.sk89q.worldedit.command.tool.brush.HollowCylinderBrush;
import com.sk89q.worldedit.command.tool.brush.HollowSphereBrush;
import com.sk89q.worldedit.command.tool.brush.OperationFactoryBrush;
import com.sk89q.worldedit.command.tool.brush.SmoothBrush;
import com.sk89q.worldedit.command.tool.brush.SphereBrush;
import com.sk89q.worldedit.extent.clipboard.BlockArrayClipboard;
import com.sk89q.worldedit.forge.preview.VoxelShellBuilder.VoxelShell;
import com.sk89q.worldedit.forge.preview.net.PacketBrushAction;
import com.sk89q.worldedit.forge.preview.net.PacketBrushSync;
import com.sk89q.worldedit.function.pattern.BlockPattern;
import com.sk89q.worldedit.function.pattern.RandomPattern;
import com.sk89q.worldedit.regions.CuboidRegion;
import com.sk89q.worldedit.regions.factory.CuboidRegionFactory;
import com.sk89q.worldedit.regions.factory.CylinderRegionFactory;
import com.sk89q.worldedit.regions.factory.SphereRegionFactory;
import com.sk89q.worldedit.session.ClipboardHolder;
import com.sk89q.worldedit.world.registry.WorldData;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;

public class BrushPreviewTest {

    @Test
    public void fromToolCapturesAllBrushKindsAndSkipsDistanceWand() {
        // DistanceWand extends BrushTool and must be skipped
        assertNull(BrushSnapshot.fromTool(280, new DistanceWand()));

        // Sphere
        BrushTool sphere = new BrushTool("worldedit.brush.sphere");
        sphere.setSize(4);
        sphere.setRange(120);
        sphere.setFill(new BlockPattern(new BaseBlock(BlockID.STONE, 0)));
        sphere.setMaterialLabel("stone");
        sphere.setMaskLabel("air");
        sphere.setBrush(new SphereBrush(), "worldedit.brush.sphere");
        BrushSnapshot.Entry spEntry = BrushSnapshot.fromTool(277, sphere);
        assertNotNull(spEntry);
        assertEquals(BrushSnapshot.KIND_SPHERE, spEntry.getBrushKind());
        assertFalse(spEntry.isHollow());
        assertEquals(4.0D, spEntry.getRadius(), 0.001D);
        assertEquals(120, spEntry.getRange());
        assertTrue(spEntry.hasBlock());
        assertEquals(BlockID.STONE, spEntry.getBlockId());
        assertEquals("stone", spEntry.getMaterialLabel());
        assertEquals("air", spEntry.getMaskLabel());

        // Hollow sphere
        sphere.setBrush(new HollowSphereBrush(), "worldedit.brush.sphere");
        BrushSnapshot.Entry hspEntry = BrushSnapshot.fromTool(277, sphere);
        assertNotNull(hspEntry);
        assertTrue(hspEntry.isHollow());
        assertEquals("Hollow Sphere", hspEntry.getBrushLabel());

        // Extinguish
        BrushTool ex = new BrushTool("worldedit.brush.ex");
        ex.setSize(5);
        ex.setOperationLabel("Extinguish");
        ex.setMaterialLabel("air");
        ex.setMaskLabel("fire");
        ex.setFill(new BlockPattern(new BaseBlock(0)));
        ex.setBrush(new SphereBrush(), "worldedit.brush.ex");
        BrushSnapshot.Entry exEntry = BrushSnapshot.fromTool(278, ex);
        assertNotNull(exEntry);
        assertEquals(BrushSnapshot.KIND_EXTINGUISH, exEntry.getBrushKind());
        assertEquals(0, exEntry.getBlockId());
        assertEquals("fire", exEntry.getMaskLabel());

        // Cylinder & Hollow Cylinder
        BrushTool cyl = new BrushTool("worldedit.brush.cylinder");
        cyl.setSize(3);
        cyl.setFill(new BlockPattern(new BaseBlock(BlockID.GLASS, 0)));
        cyl.setBrush(new CylinderBrush(6), "worldedit.brush.cylinder");
        BrushSnapshot.Entry cylEntry = BrushSnapshot.fromTool(279, cyl);
        assertNotNull(cylEntry);
        assertEquals(BrushSnapshot.KIND_CYLINDER, cylEntry.getBrushKind());
        assertEquals(6, cylEntry.getHeight());
        assertFalse(cylEntry.isHollow());

        cyl.setBrush(new HollowCylinderBrush(-4), "worldedit.brush.cylinder");
        BrushSnapshot.Entry hcylEntry = BrushSnapshot.fromTool(279, cyl);
        assertNotNull(hcylEntry);
        assertEquals(-4, hcylEntry.getHeight());
        assertTrue(hcylEntry.isHollow());

        // OperationFactoryBrush: Cuboid, Sphere, Cyl
        BrushTool shaped = new BrushTool("worldedit.brush.set");
        shaped.setSize(3);
        shaped.setOperationLabel("Set");
        shaped.setFill(new BlockPattern(new BaseBlock(BlockID.WOOD, 2)));
        shaped.setBrush(new OperationFactoryBrush(null, new CuboidRegionFactory()), "worldedit.brush.set");
        BrushSnapshot.Entry scEntry = BrushSnapshot.fromTool(281, shaped);
        assertNotNull(scEntry);
        assertEquals(BrushSnapshot.KIND_SHAPED_CUBOID, scEntry.getBrushKind());
        assertEquals("Set Cuboid", scEntry.getBrushLabel());
        assertEquals(2, scEntry.getBlockMeta());

        shaped.setBrush(new OperationFactoryBrush(null, new SphereRegionFactory()), "worldedit.brush.set");
        assertEquals(
            BrushSnapshot.KIND_SHAPED_SPHERE,
            BrushSnapshot.fromTool(281, shaped)
                .getBrushKind());

        shaped.setBrush(new OperationFactoryBrush(null, new CylinderRegionFactory(3)), "worldedit.brush.set");
        BrushSnapshot.Entry scyEntry = BrushSnapshot.fromTool(281, shaped);
        assertEquals(BrushSnapshot.KIND_SHAPED_CYL, scyEntry.getBrushKind());
        assertEquals(3, scyEntry.getHeight());

        // Smooth
        BrushTool smooth = new BrushTool("worldedit.brush.smooth");
        smooth.setSize(3);
        smooth.setBrush(new SmoothBrush(5, true), "worldedit.brush.smooth");
        BrushSnapshot.Entry smEntry = BrushSnapshot.fromTool(282, smooth);
        assertNotNull(smEntry);
        assertEquals(BrushSnapshot.KIND_SMOOTH, smEntry.getBrushKind());
        assertEquals(5, smEntry.getHeight());
        assertEquals("Smooth (Nat)", smEntry.getBrushLabel());
        assertFalse(smEntry.hasBlock());

        // Gravity
        BrushTool grav = new BrushTool("worldedit.brush.gravity");
        grav.setSize(4);
        grav.setBrush(new GravityBrush(true), "worldedit.brush.gravity");
        BrushSnapshot.Entry grEntry = BrushSnapshot.fromTool(283, grav);
        assertNotNull(grEntry);
        assertEquals(BrushSnapshot.KIND_GRAVITY, grEntry.getBrushKind());
        assertEquals(1, grEntry.getHeight());

        // Butcher
        BrushTool butcher = new BrushTool("worldedit.brush.butcher");
        butcher.setSize(6);
        butcher.setBrush(new ButcherBrush(null), "worldedit.brush.butcher");
        BrushSnapshot.Entry buEntry = BrushSnapshot.fromTool(284, butcher);
        assertNotNull(buEntry);
        assertEquals(BrushSnapshot.KIND_BUTCHER, buEntry.getBrushKind());

        // Clipboard (5x3x4)
        CuboidRegion clipRegion = new CuboidRegion(new Vector(10, 64, 10), new Vector(14, 66, 13));
        BlockArrayClipboard clip = new BlockArrayClipboard(clipRegion);
        clip.setOrigin(new Vector(10, 64, 10));
        ClipboardHolder holder = new ClipboardHolder(clip, mock(WorldData.class));
        BrushTool clipTool = new BrushTool("worldedit.brush.clipboard");
        clipTool.setBrush(new ClipboardBrush(holder, true, true), "worldedit.brush.clipboard");
        BrushSnapshot.Entry clEntry = BrushSnapshot.fromTool(285, clipTool);
        assertNotNull(clEntry);
        assertEquals(BrushSnapshot.KIND_CLIPBOARD, clEntry.getBrushKind());
        assertEquals(5, clEntry.getClipSizeX());
        assertEquals(3, clEntry.getClipSizeY());
        assertEquals(4, clEntry.getClipSizeZ());
        assertEquals(0, clEntry.getClipOffsetX());
        assertEquals(0, clEntry.getClipOffsetY());
        assertEquals(0, clEntry.getClipOffsetZ());

        // LongRangeBuildTool
        LongRangeBuildTool lr = new LongRangeBuildTool(new BaseBlock(BlockID.DIRT, 1), new BaseBlock(BlockID.AIR, 0));
        BrushSnapshot.Entry lrEntry = BrushSnapshot.fromTool(286, lr);
        assertNotNull(lrEntry);
        assertEquals(BrushSnapshot.KIND_LRBUILD, lrEntry.getBrushKind());
        assertEquals(BlockID.DIRT, lrEntry.getBlockId());
        assertEquals(1, lrEntry.getBlockMeta());
        assertEquals("1x1x1", lrEntry.getDimensionSummary());
    }

    @Test
    public void relativeSnapshotPreservesNegativeOffsetsAndNegativeHeightCylinder() {
        BrushSnapshot.Entry sphere = new BrushSnapshot.Entry(
            277,
            BrushSnapshot.KIND_SPHERE,
            false,
            3.0D,
            1,
            250,
            true,
            BlockID.STONE,
            0,
            "Sphere",
            "stone",
            "",
            0,
            0,
            0,
            0,
            0,
            0);
        SelectionSnapshot rel = sphere.toRelativeSelectionSnapshot();
        assertEquals(-3, rel.getMinY());
        assertEquals(3, rel.getMaxY());
        VoxelShell shell = VoxelShellBuilder.build(rel, 65536);
        assertTrue(shell.count > 0);
        int minShellY = Integer.MAX_VALUE;
        int maxShellY = Integer.MIN_VALUE;
        for (int i = 0; i < shell.count; i++) {
            if (shell.y[i] < minShellY) minShellY = shell.y[i];
            if (shell.y[i] > maxShellY) maxShellY = shell.y[i];
        }
        assertEquals(-3, minShellY);
        assertEquals(3, maxShellY);

        BrushSnapshot.Entry negCyl = new BrushSnapshot.Entry(
            279,
            BrushSnapshot.KIND_CYLINDER,
            false,
            2.0D,
            -4,
            250,
            true,
            BlockID.STONE,
            0,
            "Cylinder",
            "stone",
            "",
            0,
            0,
            0,
            0,
            0,
            0);
        SelectionSnapshot worldCyl = negCyl.toSelectionSnapshotAt(10, 70, 20, 0);
        assertEquals(66, worldCyl.getMinY());
        assertEquals(69, worldCyl.getMaxY());
    }

    @Test
    public void randomPatternDominantBlockSelectsHighestWeight() {
        RandomPattern rp = new RandomPattern();
        assertNull(rp.getDominantBlock());
        rp.add(new BlockPattern(new BaseBlock(BlockID.COBBLESTONE, 0)), 25.0D);
        rp.add(new BlockPattern(new BaseBlock(BlockID.STONE, 0)), 60.0D);
        rp.add(new BlockPattern(new BaseBlock(BlockID.DIRT, 1)), 15.0D);
        BaseBlock dom = rp.getDominantBlock();
        assertNotNull(dom);
        assertEquals(BlockID.STONE, dom.getId());
    }

    @Test
    public void packetBrushSyncAndActionRoundtrip() {
        BrushSnapshot.Entry entry = new BrushSnapshot.Entry(
            277,
            BrushSnapshot.KIND_CYLINDER,
            true,
            5.5D,
            8,
            300,
            true,
            BlockID.GLASS,
            3,
            "Hollow Cyl",
            "glass:3",
            "air",
            0,
            0,
            0,
            0,
            0,
            0);
        BrushSnapshot orig = new BrushSnapshot(Arrays.asList(entry));

        ByteBuf syncBuf = Unpooled.buffer();
        try {
            new PacketBrushSync(orig).toBytes(syncBuf);
            PacketBrushSync decoded = new PacketBrushSync();
            decoded.fromBytes(syncBuf);
            assertEquals(orig, decoded.getSnapshot());
        } finally {
            syncBuf.release();
        }

        PacketBrushAction action = new PacketBrushAction(
            PacketBrushAction.ACTION_CONFIGURE,
            BrushSnapshot.KIND_CLIPBOARD,
            true,
            (byte) (PacketBrushAction.FLAG_CLIP_IGNORE_AIR | PacketBrushAction.FLAG_CLIP_USE_ORIGIN),
            4.0D,
            3,
            250,
            "50%stone,50%cobble",
            "air");
        ByteBuf actBuf = Unpooled.buffer();
        try {
            action.toBytes(actBuf);
            PacketBrushAction decoded = new PacketBrushAction();
            decoded.fromBytes(actBuf);
            assertEquals(action.getAction(), decoded.getAction());
            assertEquals(action.getBrushKind(), decoded.getBrushKind());
            assertEquals(action.isHollow(), decoded.isHollow());
            assertEquals(action.getFlags(), decoded.getFlags());
            assertEquals(action.getRadius(), decoded.getRadius(), 0.0001D);
            assertEquals(action.getHeight(), decoded.getHeight());
            assertEquals(action.getRange(), decoded.getRange());
            assertEquals(action.getPattern(), decoded.getPattern());
            assertEquals(action.getMask(), decoded.getMask());
        } finally {
            actBuf.release();
        }
    }

    @Test
    public void packetBrushClipboardRoundtrip() {
        byte[] sample = new byte[] { 1, 2, 3, 4, 5, -1, 42 };
        com.sk89q.worldedit.forge.preview.net.PacketBrushClipboard pkt = new com.sk89q.worldedit.forge.preview.net.PacketBrushClipboard(
            285,
            17,
            2,
            5,
            sample);
        ByteBuf buf = Unpooled.buffer();
        try {
            pkt.toBytes(buf);
            com.sk89q.worldedit.forge.preview.net.PacketBrushClipboard decoded = new com.sk89q.worldedit.forge.preview.net.PacketBrushClipboard();
            decoded.fromBytes(buf);
            assertEquals(285, decoded.getItemId());
            assertEquals(17, decoded.getRevision());
            assertEquals(2, decoded.getChunkIndex());
            assertEquals(5, decoded.getTotalChunks());
            org.junit.Assert.assertArrayEquals(sample, decoded.getData());
        } finally {
            buf.release();
        }
    }
}
