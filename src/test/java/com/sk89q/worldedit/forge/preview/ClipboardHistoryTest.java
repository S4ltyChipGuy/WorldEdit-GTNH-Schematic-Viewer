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

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import com.sk89q.worldedit.BlockVector;
import com.sk89q.worldedit.LocalConfiguration;
import com.sk89q.worldedit.LocalSession;
import com.sk89q.worldedit.Vector;
import com.sk89q.worldedit.WorldEdit;
import com.sk89q.worldedit.WorldEditException;
import com.sk89q.worldedit.blocks.BaseBlock;
import com.sk89q.worldedit.command.SchematicCommands;
import com.sk89q.worldedit.command.SchematicCommands.FileOpStatus;
import com.sk89q.worldedit.entity.Player;
import com.sk89q.worldedit.extent.clipboard.BlockArrayClipboard;
import com.sk89q.worldedit.extent.clipboard.Clipboard;
import com.sk89q.worldedit.extent.clipboard.io.ClipboardFormat;
import com.sk89q.worldedit.extent.clipboard.io.ClipboardReader;
import com.sk89q.worldedit.forge.preview.client.ClientClipboardManager;
import com.sk89q.worldedit.forge.preview.net.PacketClipboardHistoryAction;
import com.sk89q.worldedit.forge.preview.net.PacketClipboardHistorySync;
import com.sk89q.worldedit.forge.preview.net.PacketClipboardHistorySync.EntryMeta;
import com.sk89q.worldedit.forge.preview.net.PacketClipboardThumbChunk;
import com.sk89q.worldedit.math.transform.AffineTransform;
import com.sk89q.worldedit.regions.CuboidRegion;
import com.sk89q.worldedit.session.ClipboardHistoryEntry;
import com.sk89q.worldedit.session.ClipboardHolder;
import com.sk89q.worldedit.session.SessionKey;
import com.sk89q.worldedit.session.SessionManager;
import com.sk89q.worldedit.session.SessionOwner;
import com.sk89q.worldedit.util.eventbus.EventBus;
import com.sk89q.worldedit.world.registry.LegacyWorldData;
import com.sk89q.worldedit.world.registry.WorldData;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;

public class ClipboardHistoryTest {

    @Rule
    public TemporaryFolder tempFolder = new TemporaryFolder();

    private static ClipboardHolder makeHolder(int sx, int sy, int sz, BaseBlock... blocks) throws WorldEditException {
        CuboidRegion region = new CuboidRegion(new Vector(0, 0, 0), new Vector(sx - 1, sy - 1, sz - 1));
        BlockArrayClipboard clip = new BlockArrayClipboard(region);
        for (int i = 0; i < blocks.length; i++) {
            clip.setBlock(new Vector(i % sx, 0, 0), blocks[i]);
        }
        return new ClipboardHolder(clip, LegacyWorldData.getInstance());
    }

    @Test
    public void testHistoryOrderingLabelsPinRenameDeleteClear() throws Exception {
        LocalSession session = new LocalSession();

        ClipboardHolder h1 = makeHolder(2, 2, 2, new BaseBlock(1, 0));
        ClipboardHolder h2 = makeHolder(3, 2, 2, new BaseBlock(2, 0), new BaseBlock(3, 0));
        ClipboardHolder h3 = makeHolder(2, 2, 2, new BaseBlock(4, 0));

        ClipboardHistoryEntry e1 = session.recordClipboardCopy(h1, null, false, 10, 0);
        ClipboardHistoryEntry e2 = session.recordClipboardCopy(h2, null, true, 10, 0);
        ClipboardHistoryEntry e3 = session.recordClipboardCopy(h3, "Custom Arch", false, 10, 0);

        assertEquals("Copy #1", e1.getName());
        assertFalse(e1.isFromCut());
        assertEquals("Cut #2", e2.getName());
        assertTrue(e2.isFromCut());
        assertEquals("Custom Arch", e3.getName());
        assertEquals(e3.getId(), session.getActiveClipboardHistoryId());

        List<ClipboardHistoryEntry> list = session.getClipboardHistory();
        assertEquals(3, list.size());
        assertEquals(
            e3.getId(),
            list.get(0)
                .getId());
        assertEquals(
            e2.getId(),
            list.get(1)
                .getId());
        assertEquals(
            e1.getId(),
            list.get(2)
                .getId());

        assertTrue(session.renameClipboardHistoryEntry(e2.getId(), "Renamed Cut"));
        assertEquals(
            "Renamed Cut",
            session.getClipboardHistoryEntry(e2.getId())
                .getName());

        assertTrue(session.togglePinClipboardHistoryEntry(e1.getId()));
        assertTrue(
            session.getClipboardHistoryEntry(e1.getId())
                .isPinned());

        // Removing active entry resets activeClipboardHistoryId to -1
        assertTrue(session.removeClipboardHistoryEntry(e3.getId()));
        assertEquals(-1, session.getActiveClipboardHistoryId());
        assertNull(session.getClipboardHistoryEntry(e3.getId()));

        // Clearing unpinned preserves pinned entry e1
        assertEquals(1, session.clearUnpinnedClipboardHistory());
        assertEquals(
            1,
            session.getClipboardHistory()
                .size());
        assertEquals(
            e1.getId(),
            session.getClipboardHistory()
                .get(0)
                .getId());

        // Full session clear wipes everything including pinned entries
        session.clearClipboardHistory();
        assertTrue(
            session.getClipboardHistory()
                .isEmpty());
        assertEquals(-1, session.getActiveClipboardHistoryId());
    }

    @Test
    public void testEvictionByMaxEntriesPreservesPinnedAndNewest() throws Exception {
        LocalSession session = new LocalSession();

        ClipboardHistoryEntry e1 = session
            .recordClipboardCopy(makeHolder(2, 1, 1, new BaseBlock(1, 0)), "E1", false, 2, 0);
        session.togglePinClipboardHistoryEntry(e1.getId());

        ClipboardHistoryEntry e2 = session
            .recordClipboardCopy(makeHolder(2, 1, 1, new BaseBlock(1, 0)), "E2", false, 2, 0);
        ClipboardHistoryEntry e3 = session
            .recordClipboardCopy(makeHolder(2, 1, 1, new BaseBlock(1, 0)), "E3", false, 2, 0);
        ClipboardHistoryEntry e4 = session
            .recordClipboardCopy(makeHolder(2, 1, 1, new BaseBlock(1, 0)), "E4", false, 2, 0);

        // maxEntries = 2 unpinned -> e2 should be evicted, e4 (newest), e3, and pinned e1 remain
        assertNull(session.getClipboardHistoryEntry(e2.getId()));
        assertNotNull(session.getClipboardHistoryEntry(e1.getId()));
        assertNotNull(session.getClipboardHistoryEntry(e3.getId()));
        assertNotNull(session.getClipboardHistoryEntry(e4.getId()));
        assertEquals(
            e4.getId(),
            session.getClipboardHistory()
                .get(0)
                .getId());
    }

    private static ClipboardHolder makeFilledHolder(int sx, int sy, int sz, BaseBlock block) throws WorldEditException {
        CuboidRegion region = new CuboidRegion(new Vector(0, 0, 0), new Vector(sx - 1, sy - 1, sz - 1));
        BlockArrayClipboard clip = new BlockArrayClipboard(region);
        for (int x = 0; x < sx; x++) {
            for (int y = 0; y < sy; y++) {
                for (int z = 0; z < sz; z++) {
                    clip.setBlock(new Vector(x, y, z), block);
                }
            }
        }
        return new ClipboardHolder(clip, LegacyWorldData.getInstance());
    }

    @Test
    public void testEvictionByMaxTotalBlocksPreservesPinnedAndNewest() throws Exception {
        LocalSession session = new LocalSession();

        // Each holder has 8 non-air blocks (2x2x2 filled); maxTotalBlocks = 16 (unpinned sum)
        ClipboardHistoryEntry pinned = session
            .recordClipboardCopy(makeFilledHolder(2, 2, 2, new BaseBlock(1, 0)), "Pinned", false, 10, 16);
        session.togglePinClipboardHistoryEntry(pinned.getId());

        ClipboardHistoryEntry old1 = session
            .recordClipboardCopy(makeFilledHolder(2, 2, 2, new BaseBlock(1, 0)), "Old1", false, 10, 16);
        ClipboardHistoryEntry old2 = session
            .recordClipboardCopy(makeFilledHolder(2, 2, 2, new BaseBlock(1, 0)), "Old2", false, 10, 16);
        ClipboardHistoryEntry newest = session
            .recordClipboardCopy(makeFilledHolder(2, 2, 2, new BaseBlock(1, 0)), "Newest", false, 10, 16);

        assertNotNull(session.getClipboardHistoryEntry(pinned.getId()));
        assertNull(session.getClipboardHistoryEntry(old1.getId()));
        assertNotNull(session.getClipboardHistoryEntry(old2.getId()));
        assertNotNull(session.getClipboardHistoryEntry(newest.getId()));
    }

    @Test
    public void testThumbnailSmallExactAndIgnoresRotation() throws Exception {
        WorldData wd = LegacyWorldData.getInstance();
        CuboidRegion region = new CuboidRegion(new Vector(0, 0, 0), new Vector(9, 7, 9));
        BlockArrayClipboard clip = new BlockArrayClipboard(region);
        clip.setBlock(new Vector(0, 0, 0), new BaseBlock(1, 0));
        clip.setBlock(new Vector(9, 0, 0), new BaseBlock(3, 0));
        clip.setBlock(new Vector(5, 7, 5), new BaseBlock(4, 0));

        ClipboardHolder rotated = new ClipboardHolder(clip, wd);
        rotated.setTransform(new AffineTransform().rotateY(90));

        PreviewSnapshot thumb = PreviewSnapshot.fromClipboardThumbnail(rotated, wd, "SmallThumb", 7);
        assertEquals(10, thumb.getSizeX());
        assertEquals(8, thumb.getSizeY());
        assertEquals(10, thumb.getSizeZ());
        assertEquals(3, thumb.getNonAirBlockCount());
    }

    @Test
    public void testThumbnailLargeDownsampled() throws Exception {
        WorldData wd = LegacyWorldData.getInstance();
        CuboidRegion region = new CuboidRegion(new Vector(0, 0, 0), new Vector(159, 79, 159));
        BlockArrayClipboard clip = new BlockArrayClipboard(region);
        clip.setBlock(new Vector(0, 0, 0), new BaseBlock(1, 0));
        clip.setBlock(new Vector(80, 40, 80), new BaseBlock(5, 0));
        clip.setBlock(new Vector(159, 79, 159), new BaseBlock(2, 0));

        ClipboardHolder holder = new ClipboardHolder(clip, wd);
        PreviewSnapshot thumb = PreviewSnapshot.fromClipboardThumbnail(holder, wd, "LargeThumb", 9);

        assertTrue(thumb.getSizeX() <= PreviewSnapshot.THUMBNAIL_MAX_DIM);
        assertTrue(thumb.getSizeY() <= PreviewSnapshot.THUMBNAIL_MAX_DIM);
        assertTrue(thumb.getSizeZ() <= PreviewSnapshot.THUMBNAIL_MAX_DIM);
        assertTrue(thumb.getNonAirBlockCount() > 0);
    }

    @Test
    public void testPacketRoundtrips() {
        // PacketClipboardHistorySync
        List<EntryMeta> entries = Arrays.asList(
            new EntryMeta(1, "Copy #1", 10, 5, 8, 120, 123456L, false, true),
            new EntryMeta(2, "Cut #2", 4, 4, 4, 64, 123999L, true, false));
        PacketClipboardHistorySync syncOut = new PacketClipboardHistorySync(2, true, entries);
        ByteBuf buf1 = Unpooled.buffer();
        syncOut.toBytes(buf1);
        PacketClipboardHistorySync syncIn = new PacketClipboardHistorySync();
        syncIn.fromBytes(buf1);
        assertEquals(2, syncIn.getActiveId());
        assertTrue(syncIn.canSaveSchematics());
        assertEquals(
            2,
            syncIn.getEntries()
                .size());
        assertEquals(
            "Copy #1",
            syncIn.getEntries()
                .get(0).name);
        assertFalse(
            syncIn.getEntries()
                .get(0).fromCut);
        assertTrue(
            syncIn.getEntries()
                .get(0).pinned);
        assertEquals(
            "Cut #2",
            syncIn.getEntries()
                .get(1).name);
        assertTrue(
            syncIn.getEntries()
                .get(1).fromCut);
        assertFalse(
            syncIn.getEntries()
                .get(1).pinned);
        assertEquals(
            120,
            syncIn.getEntries()
                .get(0).nonAirCount);

        // PacketClipboardThumbChunk
        byte[] payload = new byte[] { 1, 2, 3, 4, 5, -1, 42 };
        PacketClipboardThumbChunk thumbOut = new PacketClipboardThumbChunk(11, 2, 5, payload);
        ByteBuf buf2 = Unpooled.buffer();
        thumbOut.toBytes(buf2);
        PacketClipboardThumbChunk thumbIn = new PacketClipboardThumbChunk();
        thumbIn.fromBytes(buf2);
        assertEquals(11, thumbIn.getEntryId());
        assertEquals(2, thumbIn.getChunkIndex());
        assertEquals(5, thumbIn.getTotalChunks());
        assertArrayEquals(payload, thumbIn.getData());

        // PacketClipboardHistoryAction
        PacketClipboardHistoryAction actionOut = new PacketClipboardHistoryAction(
            PacketClipboardHistoryAction.ACTION_RENAME_SCHEMATIC,
            42,
            PacketClipboardHistoryAction.FLAG_OVERWRITE,
            "old_base",
            "new_base");
        ByteBuf buf3 = Unpooled.buffer();
        actionOut.toBytes(buf3);
        PacketClipboardHistoryAction actionIn = new PacketClipboardHistoryAction();
        actionIn.fromBytes(buf3);
        assertEquals(PacketClipboardHistoryAction.ACTION_RENAME_SCHEMATIC, actionIn.getAction());
        assertEquals(42, actionIn.getEntryId());
        assertEquals(PacketClipboardHistoryAction.FLAG_OVERWRITE, actionIn.getFlags());
        assertEquals("old_base", actionIn.getText());
        assertEquals("new_base", actionIn.getText2());
    }

    @Test
    public void testWriteClipboardToFileIgnoresRotationWhenBakeFalse() throws Exception {
        WorldData wd = LegacyWorldData.getInstance();
        CuboidRegion region = new CuboidRegion(new Vector(0, 0, 0), new Vector(3, 1, 1));
        BlockArrayClipboard clip = new BlockArrayClipboard(region);
        clip.setBlock(new Vector(0, 0, 0), new BaseBlock(1, 0));
        clip.setBlock(new Vector(3, 0, 0), new BaseBlock(3, 0));

        ClipboardHolder rotated = new ClipboardHolder(clip, wd);
        rotated.setTransform(new AffineTransform().rotateY(90));

        File outFile = new File(tempFolder.getRoot(), "raw_copy.schematic");
        SchematicCommands.writeClipboardToFile(rotated, outFile, false);
        assertTrue(outFile.exists());

        try (BufferedInputStream bis = new BufferedInputStream(new FileInputStream(outFile))) {
            ClipboardReader reader = ClipboardFormat.SCHEMATIC.getReader(bis);
            Clipboard loaded = reader.read(wd);
            Vector dims = loaded.getDimensions();
            assertEquals(4, dims.getBlockX());
            assertEquals(2, dims.getBlockY());
            assertEquals(2, dims.getBlockZ());
            assertEquals(
                1,
                loaded.getBlock(loaded.getMinimumPoint())
                    .getId());
            assertEquals(
                3,
                loaded.getBlock(
                    loaded.getMinimumPoint()
                        .add(3, 0, 0))
                    .getId());
        }
    }

    @Test
    public void testRenameSchematicFileStatuses() throws Exception {
        final File schemDir = tempFolder.newFolder("schematics");
        LocalConfiguration config = new LocalConfiguration() {

            @Override
            public void load() {}
        };
        config.saveDir = schemDir.getAbsolutePath();

        WorldEdit we = mock(WorldEdit.class);
        Player player = mock(Player.class);
        when(we.getConfiguration()).thenReturn(config);
        when(we.getWorkingDirectoryFile(anyString())).thenAnswer(inv -> new File((String) inv.getArgument(0)));
        when(we.getSafeOpenFile(any(Player.class), any(File.class), anyString(), anyString(), anyString()))
            .thenAnswer(inv -> {
                String name = inv.getArgument(2);
                String fileName = name.endsWith(".schematic") ? name : name + ".schematic";
                return new File((File) inv.getArgument(1), fileName);
            });
        when(we.getSafeSaveFile(any(Player.class), any(File.class), anyString(), anyString(), anyString()))
            .thenAnswer(inv -> {
                String name = inv.getArgument(2);
                String fileName = name.endsWith(".schematic") ? name : name + ".schematic";
                return new File((File) inv.getArgument(1), fileName);
            });

        File source = new File(schemDir, "alpha.schematic");
        File existing = new File(schemDir, "beta.schematic");
        assertTrue(source.createNewFile());
        assertTrue(existing.createNewFile());

        assertEquals(FileOpStatus.NOT_FOUND, SchematicCommands.renameSchematicFile(we, player, "missing", "x", false));
        assertEquals(
            FileOpStatus.SAME_FILE,
            SchematicCommands.renameSchematicFile(we, player, "alpha", "alpha", false));
        assertEquals(
            FileOpStatus.ALREADY_EXISTS,
            SchematicCommands.renameSchematicFile(we, player, "alpha", "beta", false));
        assertTrue(source.exists());
        assertTrue(existing.exists());

        assertEquals(FileOpStatus.OK, SchematicCommands.renameSchematicFile(we, player, "alpha", "gamma", false));
        assertFalse(source.exists());
        assertTrue(new File(schemDir, "gamma.schematic").exists());

        assertEquals(FileOpStatus.OK, SchematicCommands.renameSchematicFile(we, player, "gamma", "beta", true));
        assertFalse(new File(schemDir, "gamma.schematic").exists());
        assertTrue(existing.exists());
    }

    @Test
    public void testSessionManagerClearsClipboardHistories() throws Exception {
        LocalConfiguration config = new LocalConfiguration() {

            @Override
            public void load() {}
        };
        WorldEdit we = mock(WorldEdit.class);
        when(we.getEventBus()).thenReturn(new EventBus());
        when(we.getConfiguration()).thenReturn(config);
        SessionManager manager = new SessionManager(we);

        UUID u1 = UUID.randomUUID();
        UUID u2 = UUID.randomUUID();
        SessionKey k1 = mock(SessionKey.class);
        SessionKey k2 = mock(SessionKey.class);
        when(k1.getUniqueId()).thenReturn(u1);
        when(k1.isActive()).thenReturn(true);
        when(k1.getName()).thenReturn("PlayerOne");
        when(k2.getUniqueId()).thenReturn(u2);
        when(k2.isActive()).thenReturn(true);
        when(k2.getName()).thenReturn("PlayerTwo");

        SessionOwner o1 = mock(SessionOwner.class);
        SessionOwner o2 = mock(SessionOwner.class);
        when(o1.getSessionKey()).thenReturn(k1);
        when(o2.getSessionKey()).thenReturn(k2);

        LocalSession s1 = manager.get(o1);
        LocalSession s2 = manager.get(o2);
        s1.recordClipboardCopy(makeHolder(2, 2, 2, new BaseBlock(1, 0)), "S1", false, 10, 0);
        s2.recordClipboardCopy(makeHolder(2, 2, 2, new BaseBlock(2, 0)), "S2", false, 10, 0);
        assertEquals(
            1,
            s1.getClipboardHistory()
                .size());
        assertEquals(
            1,
            s2.getClipboardHistory()
                .size());

        manager.clearClipboardHistory(u1);
        assertTrue(
            s1.getClipboardHistory()
                .isEmpty());
        assertEquals(
            1,
            s2.getClipboardHistory()
                .size());

        manager.clearClipboardHistory(null);
        manager.clearClipboardHistory(UUID.randomUUID());
        assertEquals(
            1,
            s2.getClipboardHistory()
                .size());

        manager.clearAllClipboardHistories();
        assertTrue(
            s2.getClipboardHistory()
                .isEmpty());
    }

    @Test
    public void testThumbnailHuge600Downsampled() {
        WorldData wd = LegacyWorldData.getInstance();
        CuboidRegion region = new CuboidRegion(new Vector(0, 0, 0), new Vector(599, 119, 599));
        Clipboard huge = mock(Clipboard.class);
        when(huge.getRegion()).thenReturn(region);
        when(huge.getDimensions()).thenReturn(new Vector(600, 120, 600));
        BaseBlock stone = new BaseBlock(1, 0);
        BaseBlock air = new BaseBlock(0, 0);
        when(huge.getBlock(any(Vector.class))).thenAnswer(inv -> {
            Vector v = inv.getArgument(0);
            return (v.getBlockX() % 26 == 0 || (v.getBlockY() == 58 && v.getBlockZ() == 58)) ? stone : air;
        });
        when(huge.getBlock(any(BlockVector.class))).thenAnswer(inv -> {
            BlockVector v = inv.getArgument(0);
            return (v.getBlockX() % 26 == 0 || (v.getBlockY() == 58 && v.getBlockZ() == 58)) ? stone : air;
        });

        ClipboardHolder holder = new ClipboardHolder(huge, wd);
        PreviewSnapshot thumb = PreviewSnapshot.fromClipboardThumbnail(holder, wd, "Huge600", 12);

        assertTrue(thumb.getSizeX() <= PreviewSnapshot.THUMBNAIL_MAX_DIM);
        assertTrue(thumb.getSizeY() <= PreviewSnapshot.THUMBNAIL_MAX_DIM);
        assertTrue(thumb.getSizeZ() <= PreviewSnapshot.THUMBNAIL_MAX_DIM);
        assertTrue(thumb.getNonAirBlockCount() > 0);
    }

    @Test
    public void testClientNameNormalizationAndSanitization() {
        assertEquals("", ClientClipboardManager.normalizeSchemName(null));
        assertEquals("", ClientClipboardManager.normalizeSchemName("   "));
        assertEquals("folder/my_base", ClientClipboardManager.normalizeSchemName("Folder\\My_Base.SCHEMATIC"));
        assertEquals("castle", ClientClipboardManager.normalizeSchemName("  Castle.schematic "));

        assertEquals("my_copy", ClientClipboardManager.sanitizeSuggestedName(null));
        assertEquals("my_copy", ClientClipboardManager.sanitizeSuggestedName("   "));
        assertEquals("my_copy", ClientClipboardManager.sanitizeSuggestedName("///___"));
        assertEquals("Copy_10x5x8", ClientClipboardManager.sanitizeSuggestedName("Copy (10x5x8)"));
        assertEquals(
            40,
            ClientClipboardManager.sanitizeSuggestedName("abcdefghijklmnopqrstuvwxyz_0123456789_ABCDEFGHIJK")
                .length());
    }
}
