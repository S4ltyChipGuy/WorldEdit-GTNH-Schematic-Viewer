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

import java.io.File;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Level;
import java.util.logging.Logger;

import javax.annotation.Nullable;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.MinecraftServer;

import com.google.common.base.Optional;
import com.sk89q.worldedit.EditSession;
import com.sk89q.worldedit.EmptyClipboardException;
import com.sk89q.worldedit.IncompleteRegionException;
import com.sk89q.worldedit.LocalConfiguration;
import com.sk89q.worldedit.LocalSession;
import com.sk89q.worldedit.Vector;
import com.sk89q.worldedit.WorldEdit;
import com.sk89q.worldedit.WorldEditException;
import com.sk89q.worldedit.blocks.BaseBlock;
import com.sk89q.worldedit.blocks.BlockID;
import com.sk89q.worldedit.command.ClipboardCommands;
import com.sk89q.worldedit.command.HistoryCommands;
import com.sk89q.worldedit.command.PreviewCommands;
import com.sk89q.worldedit.command.SchematicCommands;
import com.sk89q.worldedit.command.tool.BrushTool;
import com.sk89q.worldedit.command.tool.InvalidToolBindException;
import com.sk89q.worldedit.command.tool.Tool;
import com.sk89q.worldedit.command.tool.brush.ClipboardBrush;
import com.sk89q.worldedit.command.tool.brush.CylinderBrush;
import com.sk89q.worldedit.command.tool.brush.GravityBrush;
import com.sk89q.worldedit.command.tool.brush.HollowCylinderBrush;
import com.sk89q.worldedit.command.tool.brush.HollowSphereBrush;
import com.sk89q.worldedit.command.tool.brush.OperationFactoryBrush;
import com.sk89q.worldedit.command.tool.brush.SmoothBrush;
import com.sk89q.worldedit.command.tool.brush.SphereBrush;
import com.sk89q.worldedit.entity.Player;
import com.sk89q.worldedit.extension.input.NoMatchException;
import com.sk89q.worldedit.extension.input.ParserContext;
import com.sk89q.worldedit.extension.platform.Actor;
import com.sk89q.worldedit.extension.platform.permission.ActorSelectorLimits;
import com.sk89q.worldedit.extent.NullExtent;
import com.sk89q.worldedit.forge.ForgeWorldEdit;
import com.sk89q.worldedit.forge.preview.net.PacketBrushAction;
import com.sk89q.worldedit.forge.preview.net.PacketBrushClipboard;
import com.sk89q.worldedit.forge.preview.net.PacketBrushSync;
import com.sk89q.worldedit.forge.preview.net.PacketClipboardHistoryAction;
import com.sk89q.worldedit.forge.preview.net.PacketClipboardHistorySync;
import com.sk89q.worldedit.forge.preview.net.PacketClipboardThumbChunk;
import com.sk89q.worldedit.forge.preview.net.PacketLoadSchematic;
import com.sk89q.worldedit.forge.preview.net.PacketOpenPreviewGui;
import com.sk89q.worldedit.forge.preview.net.PacketPreviewAction;
import com.sk89q.worldedit.forge.preview.net.PacketPreviewAnchor;
import com.sk89q.worldedit.forge.preview.net.PacketPreviewChunk;
import com.sk89q.worldedit.forge.preview.net.PacketPreviewHello;
import com.sk89q.worldedit.forge.preview.net.PacketSchematicList;
import com.sk89q.worldedit.forge.preview.net.PacketSelectionAction;
import com.sk89q.worldedit.forge.preview.net.PacketSelectionSync;
import com.sk89q.worldedit.forge.preview.net.PreviewNetwork;
import com.sk89q.worldedit.function.Contextual;
import com.sk89q.worldedit.function.EditContext;
import com.sk89q.worldedit.function.RegionFunction;
import com.sk89q.worldedit.function.RegionMaskingFilter;
import com.sk89q.worldedit.function.block.BlockReplace;
import com.sk89q.worldedit.function.factory.Apply;
import com.sk89q.worldedit.function.mask.AbstractMask;
import com.sk89q.worldedit.function.mask.BlockMask;
import com.sk89q.worldedit.function.mask.Mask;
import com.sk89q.worldedit.function.mask.Mask2D;
import com.sk89q.worldedit.function.operation.Operation;
import com.sk89q.worldedit.function.pattern.BlockPattern;
import com.sk89q.worldedit.function.pattern.Pattern;
import com.sk89q.worldedit.function.visitor.RegionVisitor;
import com.sk89q.worldedit.regions.Region;
import com.sk89q.worldedit.regions.RegionSelector;
import com.sk89q.worldedit.regions.factory.CuboidRegionFactory;
import com.sk89q.worldedit.regions.selector.ConvexPolyhedralRegionSelector;
import com.sk89q.worldedit.regions.selector.CuboidRegionSelector;
import com.sk89q.worldedit.regions.selector.CylinderRegionSelector;
import com.sk89q.worldedit.regions.selector.EllipsoidRegionSelector;
import com.sk89q.worldedit.regions.selector.ExtendingCuboidRegionSelector;
import com.sk89q.worldedit.regions.selector.Polygonal2DRegionSelector;
import com.sk89q.worldedit.regions.selector.SphereRegionSelector;
import com.sk89q.worldedit.session.ClipboardHistoryEntry;
import com.sk89q.worldedit.session.ClipboardHolder;
import com.sk89q.worldedit.session.PreviewSyncHandler;
import com.sk89q.worldedit.session.SchematicPreviewState;
import com.sk89q.worldedit.session.request.Request;
import com.sk89q.worldedit.util.operation.OperationCompletion;
import com.sk89q.worldedit.util.operation.OperationScheduler;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.PlayerEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

/**
 * Server-side coordinator for building compressed schematic preview snapshots off-thread, streaming chunks to
 * capable clients without flooding Netty, and handling GUI action packets on the server thread.
 *
 * <p>
 * Safe on dedicated servers (zero client or OpenGL imports).
 * </p>
 */
public class ForgePreviewSyncHandler implements PreviewSyncHandler {

    private static final int MAX_CHUNKS_PER_TICK = 32;
    private static final int CLIPBOARD_BRUSH_MAX_BLOCKS = 262_144;
    private static final String PERM_LOAD = "worldedit.clipboard.load|worldedit.schematic.load";
    private static final String PERM_PREVIEW = "worldedit.clipboard.paste|worldedit.schematic.load|worldedit.clipboard.load";
    private static final String PERM_TRANSFORM = "worldedit.clipboard.paste|worldedit.schematic.load|worldedit.clipboard.load|worldedit.clipboard.rotate|worldedit.clipboard.flip";
    private static final Logger logger = Logger.getLogger(ForgePreviewSyncHandler.class.getCanonicalName());

    private static volatile ForgePreviewSyncHandler activeInstance;

    private final ForgeWorldEdit mod;
    private final Set<UUID> capablePlayers = ConcurrentHashMap.newKeySet();
    private final Set<UUID> dirtySelections = ConcurrentHashMap.newKeySet();
    private final Set<UUID> dirtyBrushes = ConcurrentHashMap.newKeySet();
    private final Set<UUID> dirtyClipboardHistory = ConcurrentHashMap.newKeySet();
    private final Map<UUID, PlayerPipeline> pipelines = new ConcurrentHashMap<UUID, PlayerPipeline>();
    private final Queue<Runnable> serverTasks = new ConcurrentLinkedQueue<Runnable>();
    private final ExecutorService executor = Executors.newSingleThreadExecutor(new ThreadFactory() {

        @Override
        public Thread newThread(Runnable r) {
            Thread thread = new Thread(r, "WorldEdit-Preview-Builder");
            thread.setDaemon(true);
            return thread;
        }
    });
    private boolean registered;

    public ForgePreviewSyncHandler(ForgeWorldEdit mod) {
        this.mod = mod;
    }

    public void register() {
        if (!registered) {
            FMLCommonHandler.instance()
                .bus()
                .register(this);
            registered = true;
            activeInstance = this;
        }
    }

    public void shutdown() {
        if (activeInstance == this) {
            activeInstance = null;
        }
        if (registered) {
            FMLCommonHandler.instance()
                .bus()
                .unregister(this);
            registered = false;
        }
        executor.shutdownNow();
        serverTasks.clear();
        pipelines.clear();
        dirtySelections.clear();
        dirtyBrushes.clear();
        dirtyClipboardHistory.clear();
        capablePlayers.clear();
        try {
            WorldEdit.getInstance()
                .getSessionManager()
                .clearAllClipboardHistories();
        } catch (Throwable ignored) {}
    }

    // ------------------------------------------------------------------ PreviewSyncHandler

    @Override
    public void syncFullPreview(Player player, LocalSession session) {
        UUID uuid = player.getUniqueId();
        EntityPlayerMP mp = findPlayer(uuid);
        if (mp == null || mp.playerNetServerHandler == null) {
            return;
        }
        if (!capablePlayers.contains(uuid)) {
            return;
        }
        if (!session.hasActivePreview()) {
            clearClientPreview(player);
            return;
        }

        ClipboardHolder holder;
        try {
            holder = session.getClipboard();
        } catch (EmptyClipboardException e) {
            clearClientPreview(player);
            return;
        }

        SchematicPreviewState state = session.getPreviewState();
        final String name = state.getName();
        final Vector anchor = state.getAnchor();
        final int revision = state.getRevision();
        final int dimensionId = mp.dimension;
        LocalConfiguration config = WorldEdit.getInstance()
            .getConfiguration();
        final int maxBlocks = config != null ? config.maxPreviewBlocks : 67108864;

        // Snapshot immutable transform reference before handing off to background thread.
        final ClipboardHolder snapshotHolder = new ClipboardHolder(holder.getClipboard(), holder.getWorldData());
        snapshotHolder.setTransform(holder.getTransform());

        final PlayerPipeline pipeline = pipelineFor(uuid);
        final int generation = pipeline.generation.incrementAndGet();
        pipeline.outboundChunks.clear();

        if (executor.isShutdown()) {
            return;
        }

        executor.submit(() -> {
            if (pipeline.generation.get() != generation) {
                return;
            }
            try {
                long t0 = System.currentTimeMillis();
                PreviewSnapshot snapshot = PreviewSnapshot.fromClipboard(
                    snapshotHolder,
                    snapshotHolder.getWorldData(),
                    name,
                    anchor,
                    revision,
                    dimensionId,
                    maxBlocks,
                    () -> pipeline.generation.get() != generation);
                if (snapshot == null || pipeline.generation.get() != generation) {
                    return;
                }
                long tSnap = System.currentTimeMillis();
                byte[] encoded = PreviewSnapshotCodec.encode(snapshot);
                final byte[][] chunks = PreviewSnapshotCodec.splitIntoChunks(encoded);
                long tDone = System.currentTimeMillis();

                if (snapshot.getVolume() >= 100000L) {
                    logger.log(
                        Level.INFO,
                        "Built preview snapshot for {0}: {1}x{2}x{3} (nonAir={4}, sparse={5}, sec={6}, blocks={7}) in {8}ms, encoded to {9} bytes ({10} chunks) in {11}ms",
                        new Object[] { player.getName(), snapshot.getSizeX(), snapshot.getSizeY(), snapshot.getSizeZ(),
                            snapshot.getNonAirBlockCount(), snapshot.isSparse(), snapshot.getNonEmptySectionCount(),
                            snapshot.isBlocksIncluded(), (tSnap - t0), encoded.length, chunks.length,
                            (tDone - tSnap) });
                }

                if (pipeline.generation.get() != generation) {
                    return;
                }

                final boolean wireframeFallback = !snapshot.isBlocksIncluded();
                final long volume = snapshot.getVolume();
                final int nonAir = snapshot.getNonAirBlockCount();

                serverTasks.offer(() -> {
                    if (pipeline.generation.get() != generation) {
                        return;
                    }
                    EntityPlayerMP target = findPlayer(uuid);
                    if (target == null || target.playerNetServerHandler == null) {
                        return;
                    }
                    if (wireframeFallback) {
                        String reason = volume > PreviewSnapshot.MAX_SPARSE_VOLUME
                            ? ("bounding volume " + volume + " exceeds 1B max")
                            : (nonAir + "+ non-air blocks exceeds maxPreviewBlocks ("
                                + maxBlocks
                                + ") or sparse section cap ("
                                + PreviewSnapshot.MAX_SPARSE_NON_EMPTY_SECTIONS
                                + ")");
                        wrapPlayer(target).print(
                            "Preview " + reason
                                + "; showing wireframe only. Adjust preview.maxPreviewBlocks in worldedit.cfg (0 = unlimited).");
                    }
                    pipeline.outboundChunks.clear();
                    for (int i = 0; i < chunks.length; i++) {
                        pipeline.outboundChunks
                            .offer(new PacketPreviewChunk(revision, dimensionId, i, chunks.length, chunks[i]));
                    }
                });
            } catch (Throwable e) {
                logger.log(Level.WARNING, "Failed to build schematic preview snapshot for " + player.getName(), e);
                final String detail = e.getMessage() != null ? e.getMessage()
                    : e.getClass()
                        .getSimpleName();
                serverTasks.offer(() -> {
                    if (pipeline.generation.get() != generation) {
                        return;
                    }
                    EntityPlayerMP target = findPlayer(uuid);
                    if (target != null && target.playerNetServerHandler != null) {
                        Player p = wrapPlayer(target);
                        p.printError("Failed to build schematic preview: " + detail);
                        clearClientPreview(p);
                    }
                });
            }
        });
    }

    @Override
    public void syncPreviewAnchor(Player player, LocalSession session) {
        UUID uuid = player.getUniqueId();
        EntityPlayerMP mp = findPlayer(uuid);
        if (mp == null || mp.playerNetServerHandler == null || !capablePlayers.contains(uuid)) {
            return;
        }
        if (!session.hasActivePreview()) {
            clearClientPreview(player);
            return;
        }
        SchematicPreviewState state = session.getPreviewState();
        Vector anchor = state.getAnchor();
        PreviewNetwork.CHANNEL.sendTo(
            new PacketPreviewAnchor(
                state.getRevision(),
                mp.dimension,
                anchor.getBlockX(),
                anchor.getBlockY(),
                anchor.getBlockZ(),
                true),
            mp);
    }

    @Override
    public void clearClientPreview(Player player) {
        UUID uuid = player.getUniqueId();
        PlayerPipeline pipeline = pipelines.get(uuid);
        if (pipeline != null) {
            pipeline.generation.incrementAndGet();
            pipeline.outboundChunks.clear();
        }
        EntityPlayerMP mp = findPlayer(uuid);
        if (mp == null || mp.playerNetServerHandler == null || !capablePlayers.contains(uuid)) {
            return;
        }
        PreviewNetwork.CHANNEL.sendTo(new PacketPreviewAnchor(0, mp.dimension, 0, 0, 0, false), mp);
    }

    @Override
    public void openPreviewGui(Player player, int guiMode) {
        UUID uuid = player.getUniqueId();
        EntityPlayerMP mp = findPlayer(uuid);
        if (mp == null || mp.playerNetServerHandler == null) {
            return;
        }
        if (!capablePlayers.contains(uuid)) {
            player.printError("The schematic viewer GUI requires WorldEdit installed on your client.");
            return;
        }
        PreviewNetwork.CHANNEL.sendTo(new PacketOpenPreviewGui((byte) guiMode), mp);
    }

    @Override
    public void syncSelection(Player player, LocalSession session) {
        if (player == null) {
            return;
        }
        UUID uuid = player.getUniqueId();
        if (capablePlayers.contains(uuid)) {
            dirtySelections.add(uuid);
        }
    }

    @Override
    public void syncBrushes(Player player, LocalSession session) {
        if (player == null) {
            return;
        }
        UUID uuid = player.getUniqueId();
        if (capablePlayers.contains(uuid)) {
            dirtyBrushes.add(uuid);
        }
    }

    @Override
    public void syncClipboardHistory(Player player, LocalSession session) {
        if (player == null) {
            return;
        }
        UUID uuid = player.getUniqueId();
        if (capablePlayers.contains(uuid)) {
            dirtyClipboardHistory.add(uuid);
        }
    }

    // ------------------------------------------------------------------ Forge Events

    @SubscribeEvent
    public void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.START) {
            return;
        }

        Runnable task;
        while ((task = serverTasks.poll()) != null) {
            try {
                task.run();
            } catch (RuntimeException e) {
                logger.log(Level.WARNING, "Preview server task failed", e);
            }
        }

        if (!dirtySelections.isEmpty()) {
            java.util.Iterator<UUID> it = dirtySelections.iterator();
            while (it.hasNext()) {
                UUID uuid = it.next();
                it.remove();
                sendSelectionSnapshot(uuid);
            }
        }

        if (!dirtyBrushes.isEmpty()) {
            java.util.Iterator<UUID> it = dirtyBrushes.iterator();
            while (it.hasNext()) {
                UUID uuid = it.next();
                it.remove();
                sendBrushSnapshot(uuid);
            }
        }

        if (!dirtyClipboardHistory.isEmpty()) {
            java.util.Iterator<UUID> it = dirtyClipboardHistory.iterator();
            while (it.hasNext()) {
                UUID uuid = it.next();
                it.remove();
                sendClipboardHistory(uuid);
            }
        }

        for (Map.Entry<UUID, PlayerPipeline> entry : pipelines.entrySet()) {
            PlayerPipeline pipeline = entry.getValue();
            if (pipeline.outboundChunks.isEmpty() && pipeline.outboundBrushChunks.isEmpty()
                && pipeline.outboundThumbChunks.isEmpty()) {
                continue;
            }
            EntityPlayerMP mp = findPlayer(entry.getKey());
            if (mp == null || mp.playerNetServerHandler == null) {
                pipeline.outboundChunks.clear();
                pipeline.outboundBrushChunks.clear();
                pipeline.outboundThumbChunks.clear();
                continue;
            }
            int sent = 0;
            while (sent < MAX_CHUNKS_PER_TICK) {
                PacketPreviewChunk pkt = pipeline.outboundChunks.poll();
                if (pkt == null) {
                    break;
                }
                PreviewNetwork.CHANNEL.sendTo(pkt, mp);
                sent++;
            }
            while (sent < MAX_CHUNKS_PER_TICK) {
                PacketBrushClipboard pkt = pipeline.outboundBrushChunks.poll();
                if (pkt == null) {
                    break;
                }
                PreviewNetwork.CHANNEL.sendTo(pkt, mp);
                sent++;
            }
            while (sent < MAX_CHUNKS_PER_TICK) {
                PacketClipboardThumbChunk pkt = pipeline.outboundThumbChunks.poll();
                if (pkt == null) {
                    break;
                }
                PreviewNetwork.CHANNEL.sendTo(pkt, mp);
                sent++;
            }
        }
    }

    @SubscribeEvent
    public void onPlayerChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.player == null) {
            return;
        }
        UUID uuid = event.player.getUniqueID();
        if (capablePlayers.contains(uuid)) {
            dirtySelections.add(uuid);
            dirtyBrushes.add(uuid);
            dirtyClipboardHistory.add(uuid);
        }
    }

    @SubscribeEvent
    public void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.player == null) {
            return;
        }
        UUID uuid = event.player.getUniqueID();
        capablePlayers.remove(uuid);
        dirtySelections.remove(uuid);
        dirtyBrushes.remove(uuid);
        dirtyClipboardHistory.remove(uuid);
        PlayerPipeline pipeline = pipelines.remove(uuid);
        if (pipeline != null) {
            pipeline.generation.incrementAndGet();
            pipeline.brushClipboardGen.incrementAndGet();
            pipeline.outboundChunks.clear();
            pipeline.outboundBrushChunks.clear();
            pipeline.outboundThumbChunks.clear();
        }
        // Session-only clipboard history resets immediately when leaving the world/server.
        try {
            WorldEdit.getInstance()
                .getSessionManager()
                .clearClipboardHistory(uuid);
            LocalSession session = WorldEdit.getInstance()
                .getSessionManager()
                .findByName(event.player.getCommandSenderName());
            if (session != null) {
                session.clearClipboardHistory();
            }
        } catch (Throwable ignored) {}
    }

    // ------------------------------------------------------------------ C2S Packet Entry Points (Netty thread)

    public static void handleHello(EntityPlayerMP mp, PacketPreviewHello msg) {
        ForgePreviewSyncHandler handler = activeInstance;
        if (handler == null || msg.getProtocolVersion() != PreviewNetwork.PROTOCOL_VERSION) {
            return;
        }
        final UUID uuid = mp.getUniqueID();
        handler.capablePlayers.add(uuid);
        handler.dirtySelections.add(uuid);
        handler.dirtyBrushes.add(uuid);
        handler.dirtyClipboardHistory.add(uuid);
        handler.serverTasks.offer(() -> {
            if (activeInstance != handler) {
                return;
            }
            EntityPlayerMP online = findPlayer(uuid);
            if (online == null) {
                return;
            }
            Player player = handler.wrapPlayer(online);
            LocalSession session = WorldEdit.getInstance()
                .getSessionManager()
                .get(player);
            if (session.hasActivePreview()) {
                handler.syncFullPreview(player, session);
            }
        });
    }

    public static void handleRequestSchematicList(EntityPlayerMP mp) {
        ForgePreviewSyncHandler handler = activeInstance;
        if (handler == null) {
            return;
        }
        final UUID uuid = mp.getUniqueID();
        handler.capablePlayers.add(uuid);
        handler.serverTasks.offer(() -> {
            if (activeInstance == handler) {
                handler.processSchematicListRequest(uuid);
            }
        });
    }

    public static void handleLoadSchematic(EntityPlayerMP mp, PacketLoadSchematic msg) {
        ForgePreviewSyncHandler handler = activeInstance;
        if (handler == null) {
            return;
        }
        final UUID uuid = mp.getUniqueID();
        handler.capablePlayers.add(uuid);
        final String filename = msg.getFilename();
        handler.serverTasks.offer(() -> {
            if (activeInstance == handler) {
                handler.processLoadSchematic(uuid, filename);
            }
        });
    }

    public static void handleAction(EntityPlayerMP mp, PacketPreviewAction msg) {
        ForgePreviewSyncHandler handler = activeInstance;
        if (handler == null) {
            return;
        }
        final UUID uuid = mp.getUniqueID();
        handler.capablePlayers.add(uuid);
        handler.serverTasks.offer(() -> {
            if (activeInstance == handler) {
                handler.processAction(uuid, msg);
            }
        });
    }

    public static void handleSelectionAction(EntityPlayerMP mp, PacketSelectionAction msg) {
        ForgePreviewSyncHandler handler = activeInstance;
        if (handler == null) {
            return;
        }
        final UUID uuid = mp.getUniqueID();
        handler.capablePlayers.add(uuid);
        handler.serverTasks.offer(() -> {
            if (activeInstance == handler) {
                handler.processSelectionAction(uuid, msg);
            }
        });
    }

    public static void handleBrushAction(EntityPlayerMP mp, PacketBrushAction msg) {
        ForgePreviewSyncHandler handler = activeInstance;
        if (handler == null || mp == null) {
            return;
        }
        final UUID uuid = mp.getUniqueID();
        handler.capablePlayers.add(uuid);
        handler.serverTasks.offer(() -> {
            if (activeInstance == handler) {
                handler.processBrushAction(uuid, msg);
            }
        });
    }

    public static void handleClipboardHistoryAction(EntityPlayerMP mp, PacketClipboardHistoryAction msg) {
        ForgePreviewSyncHandler handler = activeInstance;
        if (handler == null || mp == null) {
            return;
        }
        final UUID uuid = mp.getUniqueID();
        handler.capablePlayers.add(uuid);
        handler.serverTasks.offer(() -> {
            if (activeInstance == handler) {
                handler.processClipboardHistoryAction(uuid, msg);
            }
        });
    }

    // ------------------------------------------------------------------ Server Thread Processing

    private void processSchematicListRequest(UUID uuid) {
        EntityPlayerMP mp = findPlayer(uuid);
        if (mp == null || mp.playerNetServerHandler == null) {
            return;
        }

        WorldEdit we = WorldEdit.getInstance();
        Player player = wrapPlayer(mp);
        LocalSession session = we.getSessionManager()
            .get(player);

        boolean hasClipboard = false;
        String clipboardName = "";
        try {
            session.getClipboard();
            hasClipboard = true;
            clipboardName = session.getClipboardName() != null ? session.getClipboardName() : "Clipboard";
        } catch (EmptyClipboardException ignored) {}

        boolean hasSelection = false;
        if (hasAnyPermission(player, "worldedit.clipboard.copy")) {
            try {
                session.getSelection(player.getWorld());
                hasSelection = true;
            } catch (IncompleteRegionException ignored) {}
        }

        if (!hasAnyPermission(player, PERM_LOAD)) {
            PreviewNetwork.CHANNEL.sendTo(
                new PacketSchematicList(false, "", Collections.emptyList(), hasClipboard, clipboardName, hasSelection),
                mp);
            return;
        }

        LocalConfiguration config = we.getConfiguration();
        final String saveDirHint = config != null ? config.saveDir : "schematics";
        final File saveDir = we.getWorkingDirectoryFile(saveDirHint);
        final boolean finalHasClipboard = hasClipboard;
        final String finalClipboardName = clipboardName;
        final boolean finalHasSelection = hasSelection;

        if (executor.isShutdown()) {
            return;
        }

        executor.submit(() -> {
            final List<SchematicFileEntry> entries = SchematicFileEntry.scanSchematics(saveDir);
            serverTasks.offer(() -> {
                EntityPlayerMP currentMp = findPlayer(uuid);
                if (currentMp == null || currentMp.playerNetServerHandler == null) {
                    return;
                }
                PreviewNetwork.CHANNEL.sendTo(
                    new PacketSchematicList(
                        true,
                        saveDirHint,
                        entries,
                        finalHasClipboard,
                        finalClipboardName,
                        finalHasSelection),
                    currentMp);
            });
        });
    }

    private void processLoadSchematic(UUID uuid, String filename) {
        EntityPlayerMP mp = findPlayer(uuid);
        if (mp == null || mp.playerNetServerHandler == null) {
            return;
        }
        WorldEdit we = WorldEdit.getInstance();
        Player player = wrapPlayer(mp);
        LocalSession session = we.getSessionManager()
            .get(player);

        if (filename == null || filename.isEmpty()) {
            if (!hasAnyPermission(player, PERM_PREVIEW)) {
                player.printError("You are not permitted to preview schematics.");
                clearClientPreview(player);
                return;
            }
            try {
                PreviewCommands.turnOn(we, player, session);
            } catch (WorldEditException e) {
                player.printError(describeError(e));
                clearClientPreview(player);
            }
            return;
        }

        if (!hasAnyPermission(player, PERM_LOAD)) {
            player.printError("You are not permitted to load schematics.");
            clearClientPreview(player);
            return;
        }

        OperationScheduler scheduler = we.getOperationScheduler();
        if (scheduler.queuedJobs(player.getUniqueId()) >= OperationScheduler.MAX_QUEUED_JOBS) {
            player.printError(OperationScheduler.TOO_MANY_QUEUED);
            clearClientPreview(player);
            return;
        }

        Request.reset();
        EditSession editSession = session.createEditSession(player);
        editSession.enableQueue();
        try {
            SchematicCommands.load(we, player, session, editSession, "schematic", filename, true);
        } catch (WorldEditException e) {
            player.printError(describeError(e));
            clearClientPreview(player);
        } finally {
            scheduler.whenFinished(player, editSession, () -> {
                session.remember(editSession);
                we.flushBlockBag(player, editSession);
            });
        }
    }

    private void processAction(UUID uuid, PacketPreviewAction msg) {
        EntityPlayerMP mp = findPlayer(uuid);
        if (mp == null || mp.playerNetServerHandler == null) {
            return;
        }
        WorldEdit we = WorldEdit.getInstance();
        Player player = wrapPlayer(mp);
        LocalSession session = we.getSessionManager()
            .get(player);

        try {
            switch (msg.getAction()) {
                case PacketPreviewAction.ACTION_SET_ANCHOR:
                    if (!checkAnyPermission(player, PERM_PREVIEW)) return;
                    PreviewCommands.setPosition(we, player, session, msg.getX(), msg.getY(), msg.getZ(), false);
                    break;

                case PacketPreviewAction.ACTION_MOVE_DELTA:
                    if (!checkAnyPermission(player, PERM_PREVIEW)) return;
                    PreviewCommands.moveBy(we, player, session, msg.getX(), msg.getY(), msg.getZ(), false);
                    break;

                case PacketPreviewAction.ACTION_MOVE_HERE:
                    if (!checkAnyPermission(player, PERM_PREVIEW)) return;
                    PreviewCommands.moveHere(we, player, session, false);
                    break;

                case PacketPreviewAction.ACTION_ROTATE_Y:
                    if (!checkAnyPermission(player, PERM_TRANSFORM)) return;
                    PreviewCommands.rotateY(we, player, session, msg.getX(), false);
                    break;

                case PacketPreviewAction.ACTION_FLIP:
                    if (!checkAnyPermission(player, PERM_TRANSFORM)) return;
                    PreviewCommands.flipAxis(we, player, session, msg.getX(), false);
                    break;

                case PacketPreviewAction.ACTION_RESET_TRANSFORM:
                    if (!checkAnyPermission(player, PERM_TRANSFORM)) return;
                    PreviewCommands.resetTransform(we, player, session, false);
                    break;

                case PacketPreviewAction.ACTION_BUILD:
                    if (!checkAnyPermission(player, "worldedit.clipboard.paste")) return;
                    executeBuildAction(we, player, session, msg.getFlags());
                    break;

                case PacketPreviewAction.ACTION_CLEAR:
                    if (!checkAnyPermission(player, PERM_PREVIEW)) return;
                    PreviewCommands.clearPreview(we, player, session, false);
                    break;

                case PacketPreviewAction.ACTION_ACTIVATE_CLIPBOARD:
                    if (!checkAnyPermission(player, PERM_PREVIEW)) return;
                    PreviewCommands.turnOn(we, player, session);
                    break;

                case PacketPreviewAction.ACTION_SMART_OPEN:
                    handleSmartOpenAction(we, player, session);
                    break;

                case PacketPreviewAction.ACTION_COPY_SELECTION:
                    if (!checkAnyPermission(player, "worldedit.clipboard.copy")) {
                        clearClientPreview(player);
                        return;
                    }
                    executeCopySelectionAction(we, player, session);
                    break;

                default:
                    break;
            }
        } catch (WorldEditException e) {
            player.printError(describeError(e));
        }
    }

    private void handleSmartOpenAction(WorldEdit we, Player player, LocalSession session) {
        if (session.hasActivePreview() || session.isCopyingClipboard() || session.isLoadingClipboard()) {
            openPreviewGui(player, PreviewSyncHandler.GUI_CONTROL);
            return;
        }
        if (!session.isPreviewDismissed() && hasAnyPermission(player, PERM_PREVIEW)) {
            try {
                session.getClipboard();
                PreviewCommands.activateAtDefaultAnchor(we, player, session, null, true);
                openPreviewGui(player, PreviewSyncHandler.GUI_CONTROL);
                return;
            } catch (EmptyClipboardException ignored) {}
        }
        openPreviewGui(player, PreviewSyncHandler.GUI_BROWSER);
    }

    private void executeCopySelectionAction(WorldEdit we, Player player, LocalSession session)
        throws WorldEditException {
        OperationScheduler scheduler = we.getOperationScheduler();
        if (scheduler.queuedJobs(player.getUniqueId()) >= OperationScheduler.MAX_QUEUED_JOBS) {
            player.printError(OperationScheduler.TOO_MANY_QUEUED);
            clearClientPreview(player);
            return;
        }
        Region selection;
        try {
            selection = session.getSelection(player.getWorld());
        } catch (IncompleteRegionException e) {
            player.printError("Make a wand selection first (left-click pos1, right-click pos2).");
            clearClientPreview(player);
            return;
        }

        Request.reset();
        EditSession editSession = session.createEditSession(player);
        editSession.enableQueue();
        try {
            ClipboardCommands.copy(we, player, session, editSession, selection, false, null, true, true);
        } finally {
            scheduler.whenFinished(player, editSession, () -> {
                session.remember(editSession);
                we.flushBlockBag(player, editSession);
            });
        }
    }

    private void executeBuildAction(WorldEdit we, Player player, LocalSession session, byte flags)
        throws WorldEditException {
        OperationScheduler scheduler = we.getOperationScheduler();
        if (scheduler.queuedJobs(player.getUniqueId()) >= OperationScheduler.MAX_QUEUED_JOBS) {
            player.printError(OperationScheduler.TOO_MANY_QUEUED);
            return;
        }
        if (session.isHistoryHeld()) {
            player.printError(OperationScheduler.HISTORY_HELD);
            return;
        }

        Request.reset();
        EditSession editSession = session.createEditSession(player);
        editSession.enableQueue();
        try {
            boolean ignoreAir = (flags & PacketPreviewAction.BUILD_FLAG_IGNORE_AIR) != 0;
            boolean selectPasted = (flags & PacketPreviewAction.BUILD_FLAG_SELECT_PASTED) != 0;
            PreviewCommands.build(we, player, session, editSession, ignoreAir, selectPasted);
        } finally {
            scheduler.whenFinished(player, editSession, () -> {
                session.remember(editSession);
                we.flushBlockBag(player, editSession);
            });
        }
    }

    private void sendSelectionSnapshot(UUID uuid) {
        EntityPlayerMP mp = findPlayer(uuid);
        if (mp == null || mp.playerNetServerHandler == null || !capablePlayers.contains(uuid)) {
            return;
        }
        WorldEdit we = WorldEdit.getInstance();
        Player player = wrapPlayer(mp);
        LocalSession session = we.getSessionManager()
            .get(player);
        RegionSelector selector = session.getRegionSelector(player.getWorld());
        SelectionSnapshot snapshot = SelectionSnapshot.fromSelector(selector, mp.dimension);
        PreviewNetwork.CHANNEL.sendTo(new PacketSelectionSync(snapshot), mp);
    }

    private void processSelectionAction(UUID uuid, PacketSelectionAction msg) {
        EntityPlayerMP mp = findPlayer(uuid);
        if (mp == null || mp.playerNetServerHandler == null) {
            return;
        }
        WorldEdit we = WorldEdit.getInstance();
        Player player = wrapPlayer(mp);
        LocalSession session = we.getSessionManager()
            .get(player);

        try {
            switch (msg.getAction()) {
                case PacketSelectionAction.ACTION_SET_MODE:
                    executeSetSelectionMode(player, session, msg.getMode());
                    break;
                case PacketSelectionAction.ACTION_FILL:
                    if (!checkAnyPermission(player, "worldedit.region.set")) return;
                    executeSelectionFill(we, player, session, msg.getPattern(), false);
                    break;
                case PacketSelectionAction.ACTION_HOLLOW:
                    if (!checkAnyPermission(
                        player,
                        "worldedit.region.set|worldedit.region.faces|worldedit.region.walls")) return;
                    executeSelectionFill(we, player, session, msg.getPattern(), true);
                    break;
                case PacketSelectionAction.ACTION_CLEAR:
                    if (!checkAnyPermission(player, "worldedit.region.set")) return;
                    executeSelectionFill(we, player, session, "air", false);
                    break;
                case PacketSelectionAction.ACTION_UNDO:
                    if (!checkAnyPermission(player, "worldedit.history.undo")) return;
                    new HistoryCommands(we).undo(player, session, 1, null);
                    break;
                case PacketSelectionAction.ACTION_DESELECT:
                    session.getRegionSelector(player.getWorld())
                        .clear();
                    session.dispatchCUISelection(player);
                    dirtySelections.add(uuid);
                    player.print("Selection cleared.");
                    break;
                case PacketSelectionAction.ACTION_REQUEST_SYNC:
                    dirtySelections.add(uuid);
                    break;
                default:
                    break;
            }
        } catch (WorldEditException e) {
            player.printError(describeError(e));
        }
    }

    private void executeSetSelectionMode(Player player, LocalSession session, byte mode) {
        com.sk89q.worldedit.world.World world = player.getWorld();
        RegionSelector oldSelector = session.getRegionSelector(world);
        RegionSelector selector;
        switch (mode) {
            case SelectionSnapshot.MODE_EXTEND:
                selector = new ExtendingCuboidRegionSelector(oldSelector);
                player.print("Cuboid: left click for a starting point, right click to extend");
                break;
            case SelectionSnapshot.MODE_SPHERE:
                selector = new SphereRegionSelector(oldSelector);
                player.print("Sphere selector: left click=center, right click to set radius");
                break;
            case SelectionSnapshot.MODE_ELLIPSOID:
                selector = new EllipsoidRegionSelector(oldSelector);
                player.print("Ellipsoid selector: left click=center, right click to extend");
                break;
            case SelectionSnapshot.MODE_CYLINDER:
                selector = new CylinderRegionSelector(oldSelector);
                player.print("Cylindrical selector: Left click=center, right click to extend.");
                break;
            case SelectionSnapshot.MODE_POLY: {
                selector = new Polygonal2DRegionSelector(oldSelector);
                player.print("2D polygon selector: Left/right click to add a point.");
                Optional<Integer> limit = ActorSelectorLimits.forActor(player)
                    .getPolygonVertexLimit();
                if (limit.isPresent()) {
                    player.print(limit.get() + " points maximum.");
                }
                break;
            }
            case SelectionSnapshot.MODE_CONVEX: {
                selector = new ConvexPolyhedralRegionSelector(oldSelector);
                player.print("Convex polyhedral selector: Left click=First vertex, right click to add more.");
                Optional<Integer> limit = ActorSelectorLimits.forActor(player)
                    .getPolyhedronVertexLimit();
                if (limit.isPresent()) {
                    player.print(limit.get() + " points maximum.");
                }
                break;
            }
            case SelectionSnapshot.MODE_CUBOID:
            default:
                selector = new CuboidRegionSelector(oldSelector);
                player.print("Cuboid: left click for point 1, right click for point 2");
                break;
        }
        session.setRegionSelector(world, selector);
        session.dispatchCUISelection(player);
        dirtySelections.add(player.getUniqueId());
    }

    private void executeSelectionFill(WorldEdit we, Player player, LocalSession session, String rawPattern,
        boolean hollowOnly) throws WorldEditException {
        OperationScheduler scheduler = we.getOperationScheduler();
        if (scheduler.queuedJobs(player.getUniqueId()) >= OperationScheduler.MAX_QUEUED_JOBS) {
            player.printError(OperationScheduler.TOO_MANY_QUEUED);
            return;
        }
        if (session.isHistoryHeld()) {
            player.printError(OperationScheduler.HISTORY_HELD);
            return;
        }

        Region selection;
        try {
            selection = session.getSelection(player.getWorld())
                .clone();
        } catch (IncompleteRegionException e) {
            player.printError("Make a complete selection first.");
            return;
        }

        String patternInput = rawPattern != null ? rawPattern.trim() : "";
        if (patternInput.isEmpty()) {
            patternInput = "hand";
        }

        ParserContext ctx = new ParserContext();
        ctx.setActor(player);
        ctx.setWorld(player.getWorld());
        ctx.setSession(session);
        Pattern pattern;
        try {
            pattern = we.getPatternFactory()
                .parseFromInput(patternInput, ctx);
        } catch (NoMatchException e) {
            player.printError(e.getMessage());
            return;
        }

        Request.reset();
        EditSession editSession = session.createEditSession(player);
        editSession.enableQueue();
        try {
            final Region targetRegion = selection;
            BlockReplace replace = new BlockReplace(editSession, pattern);
            Operation op;
            if (hollowOnly) {
                Mask boundaryMask = new AbstractMask() {

                    @Override
                    public boolean test(Vector vector) {
                        return VoxelShellBuilder.isOnRegionBoundary(targetRegion, vector);
                    }

                    @Nullable
                    @Override
                    public Mask2D toMask2D() {
                        return null;
                    }
                };
                op = new RegionVisitor(targetRegion, new RegionMaskingFilter(boundaryMask, replace));
            } else {
                op = new RegionVisitor(targetRegion, replace);
            }
            final RegionVisitor visitor = (RegionVisitor) op;
            final String label = hollowOnly ? "Hollow shell"
                : ("air".equalsIgnoreCase(patternInput) ? "Clear" : "Fill");
            scheduler.submit(player, editSession, op, new OperationCompletion() {

                @Override
                public void onSuccess() {
                    player.print(label + " completed (" + visitor.getAffected() + " block(s) affected).");
                }

                @Override
                public void onFailure(WorldEditException e) {
                    player.printError(describeError(e));
                }
            });
        } finally {
            scheduler.whenFinished(player, editSession, () -> {
                session.remember(editSession);
                we.flushBlockBag(player, editSession);
            });
        }
    }

    private void sendBrushSnapshot(UUID uuid) {
        EntityPlayerMP mp = findPlayer(uuid);
        if (mp == null || mp.playerNetServerHandler == null || !capablePlayers.contains(uuid)) {
            return;
        }
        WorldEdit we = WorldEdit.getInstance();
        Player player = wrapPlayer(mp);
        LocalSession session = we.getSessionManager()
            .get(player);
        BrushSnapshot snapshot = BrushSnapshot.fromSession(session);
        PreviewNetwork.CHANNEL.sendTo(new PacketBrushSync(snapshot), mp);

        if (executor.isShutdown()) {
            return;
        }

        final PlayerPipeline pipeline = pipelineFor(uuid);
        final int brushGen = pipeline.brushClipboardGen.incrementAndGet();
        pipeline.outboundBrushChunks.clear();

        Map<Integer, Tool> tools = session.getBoundTools();
        for (Map.Entry<Integer, Tool> mapEntry : tools.entrySet()) {
            Tool rawTool = mapEntry.getValue();
            if (!(rawTool instanceof BrushTool)) {
                continue;
            }
            BrushTool bt = (BrushTool) rawTool;
            if (!(bt.getBrush() instanceof ClipboardBrush)) {
                continue;
            }
            ClipboardBrush cb = (ClipboardBrush) bt.getBrush();
            ClipboardHolder holder = cb.getClipboardHolder();
            if (holder == null || holder.getClipboard() == null) {
                continue;
            }
            final int itemId = mapEntry.getKey();
            final int dimId = mp.dimension;
            final ClipboardHolder snapshotHolder = new ClipboardHolder(holder.getClipboard(), holder.getWorldData());
            snapshotHolder.setTransform(holder.getTransform());

            executor.submit(() -> {
                if (pipeline.brushClipboardGen.get() != brushGen) {
                    return;
                }
                try {
                    PreviewSnapshot clipSnap = PreviewSnapshot.fromClipboard(
                        snapshotHolder,
                        snapshotHolder.getWorldData(),
                        "ClipboardBrush",
                        Vector.ZERO,
                        brushGen,
                        dimId,
                        CLIPBOARD_BRUSH_MAX_BLOCKS,
                        () -> pipeline.brushClipboardGen.get() != brushGen);
                    if (clipSnap == null || pipeline.brushClipboardGen.get() != brushGen) {
                        return;
                    }
                    if (!clipSnap.isBlocksIncluded()) {
                        serverTasks.offer(() -> {
                            if (pipeline.brushClipboardGen.get() == brushGen) {
                                pipeline.outboundBrushChunks
                                    .offer(new PacketBrushClipboard(itemId, brushGen, 0, 0, new byte[0]));
                            }
                        });
                        return;
                    }
                    byte[] encoded = PreviewSnapshotCodec.encode(clipSnap);
                    final byte[][] chunks = PreviewSnapshotCodec.splitIntoChunks(encoded);
                    serverTasks.offer(() -> {
                        if (pipeline.brushClipboardGen.get() != brushGen) {
                            return;
                        }
                        for (int i = 0; i < chunks.length; i++) {
                            pipeline.outboundBrushChunks
                                .offer(new PacketBrushClipboard(itemId, brushGen, i, chunks.length, chunks[i]));
                        }
                    });
                } catch (Throwable t) {
                    logger.log(Level.FINE, "Failed to encode clipboard brush preview for item " + itemId, t);
                }
            });
        }
    }

    private void processBrushAction(UUID uuid, PacketBrushAction msg) {
        EntityPlayerMP mp = findPlayer(uuid);
        if (mp == null || mp.playerNetServerHandler == null) {
            return;
        }
        WorldEdit we = WorldEdit.getInstance();
        Player player = wrapPlayer(mp);
        LocalSession session = we.getSessionManager()
            .get(player);

        try {
            switch (msg.getAction()) {
                case PacketBrushAction.ACTION_REQUEST_SYNC:
                    dirtyBrushes.add(uuid);
                    break;
                case PacketBrushAction.ACTION_UNDO:
                    if (!checkAnyPermission(player, "worldedit.history.undo")) return;
                    new HistoryCommands(we).undo(player, session, 1, null);
                    break;
                case PacketBrushAction.ACTION_UNBIND: {
                    int item = player.getItemInHand();
                    if (item <= 0) {
                        player.printError("Hold the brush item to unbind.");
                        return;
                    }
                    session.setTool(item, null);
                    dirtyBrushes.add(uuid);
                    player.print("Brush unbound from your current item.");
                    break;
                }
                case PacketBrushAction.ACTION_CONFIGURE:
                    configureBrushFromGui(we, player, session, msg);
                    break;
                default:
                    break;
            }
        } catch (InvalidToolBindException e) {
            player.printError(e.getMessage() != null ? e.getMessage() : "Hold a non-block tool item (not the wand).");
        } catch (WorldEditException e) {
            player.printError(describeError(e));
        }
    }

    private void configureBrushFromGui(WorldEdit we, Player player, LocalSession session, PacketBrushAction msg)
        throws WorldEditException {
        int item = player.getItemInHand();
        if (item <= 0) {
            player.printError("Hold a non-block tool item (not the wand) to bind a brush.");
            return;
        }

        double radius = Math.max(1.0D, msg.getRadius());
        int height = msg.getHeight();
        int range = msg.getRange() > 0 ? Math.min(msg.getRange(), 500) : -1;
        boolean hollow = msg.isHollow();
        byte flags = msg.getFlags();
        byte kind = msg.getBrushKind();

        we.checkMaxBrushRadius(radius);

        ParserContext ctx = new ParserContext();
        ctx.setActor(player);
        ctx.setWorld(player.getWorld());
        ctx.setSession(session);

        String maskInput = msg.getMask()
            .trim();
        Mask mask = null;
        String maskLabel = null;
        if (!maskInput.isEmpty() && kind != BrushSnapshot.KIND_EXTINGUISH) {
            try {
                mask = we.getMaskFactory()
                    .parseFromInput(maskInput, ctx);
                maskLabel = maskInput;
            } catch (NoMatchException e) {
                player.printError("Invalid mask: " + e.getMessage());
                return;
            }
        }

        String patInput = msg.getPattern()
            .trim();
        boolean needsBlock = (kind == BrushSnapshot.KIND_SPHERE || kind == BrushSnapshot.KIND_CYLINDER
            || kind == BrushSnapshot.KIND_SHAPED_CUBOID);
        Pattern fill = null;
        String matLabel = null;
        if (needsBlock) {
            String effectivePat = patInput.isEmpty() ? "stone" : patInput;
            try {
                fill = we.getPatternFactory()
                    .parseFromInput(effectivePat, ctx);
                matLabel = effectivePat;
            } catch (NoMatchException e) {
                player.printError("Invalid pattern: " + e.getMessage());
                return;
            }
        }

        BrushTool tool;
        String confirm;
        switch (kind) {
            case BrushSnapshot.KIND_CYLINDER: {
                if (!checkAnyPermission(player, "worldedit.brush.cylinder")) return;
                int h = height == 0 ? 1 : height;
                we.checkMaxBrushRadius(Math.abs(h));
                tool = session.getBrushTool(item);
                tool.setFill(fill);
                tool.setMaterialLabel(matLabel);
                tool.setOperationLabel(null);
                tool.setSize(radius);
                tool.setBrush(hollow ? new HollowCylinderBrush(h) : new CylinderBrush(h), "worldedit.brush.cylinder");
                confirm = String
                    .format("Cylinder brush configured (R:%.0f, H:%d%s).", radius, h, hollow ? ", hollow" : "");
                break;
            }
            case BrushSnapshot.KIND_SHAPED_CUBOID: {
                if (!checkAnyPermission(player, "worldedit.brush.set")) return;
                final Pattern boundFill = fill;
                Contextual<Operation> opFactory = new Apply(new Contextual<RegionFunction>() {

                    @Override
                    public RegionFunction createFromContext(EditContext context) {
                        Pattern p = context.getFill() != null ? context.getFill() : boundFill;
                        return new BlockReplace(
                            context.getDestination() != null ? context.getDestination() : new NullExtent(),
                            p);
                    }
                });
                tool = session.getBrushTool(item);
                tool.setFill(fill);
                tool.setMaterialLabel(matLabel);
                tool.setOperationLabel("Set");
                tool.setSize((int) radius);
                tool.setBrush(new OperationFactoryBrush(opFactory, new CuboidRegionFactory()), "worldedit.brush.set");
                confirm = String.format("Cuboid brush configured (R:%d).", (int) radius);
                break;
            }
            case BrushSnapshot.KIND_SMOOTH: {
                if (!checkAnyPermission(player, "worldedit.brush.smooth")) return;
                int iter = Math.max(1, Math.min(10, height <= 0 ? 4 : height));
                tool = session.getBrushTool(item);
                tool.setSize(radius);
                tool.setOperationLabel(null);
                tool.setMaterialLabel(null);
                tool.setBrush(new SmoothBrush(iter, false), "worldedit.brush.smooth");
                confirm = String.format("Smooth brush configured (R:%.0f, %dx).", radius, iter);
                break;
            }
            case BrushSnapshot.KIND_GRAVITY: {
                if (!checkAnyPermission(player, "worldedit.brush.gravity")) return;
                boolean fullY = height == 1;
                tool = session.getBrushTool(item);
                tool.setSize(radius);
                tool.setOperationLabel(null);
                tool.setMaterialLabel(null);
                tool.setBrush(new GravityBrush(fullY), "worldedit.brush.gravity");
                confirm = String.format("Gravity brush configured (R:%.0f%s).", radius, fullY ? ", FullY" : "");
                break;
            }
            case BrushSnapshot.KIND_EXTINGUISH: {
                if (!checkAnyPermission(player, "worldedit.brush.ex")) return;
                tool = session.getBrushTool(item);
                tool.setFill(new BlockPattern(new BaseBlock(0)));
                tool.setOperationLabel("Extinguish");
                tool.setMaterialLabel("air");
                tool.setSize(radius);
                tool.setBrush(new SphereBrush(), "worldedit.brush.ex");
                mask = new BlockMask(player.getWorld(), new BaseBlock(BlockID.FIRE));
                maskLabel = "fire";
                confirm = String.format("Extinguish brush configured (R:%.0f).", radius);
                break;
            }
            case BrushSnapshot.KIND_CLIPBOARD: {
                if (!checkAnyPermission(player, "worldedit.brush.clipboard")) return;
                ClipboardHolder holder = session.getClipboard();
                Vector size = holder.getClipboard()
                    .getDimensions();
                we.checkMaxBrushRadius(size.getBlockX());
                we.checkMaxBrushRadius(size.getBlockY());
                we.checkMaxBrushRadius(size.getBlockZ());
                boolean ignoreAir = (flags & PacketBrushAction.FLAG_CLIP_IGNORE_AIR) != 0;
                boolean useOrigin = (flags & PacketBrushAction.FLAG_CLIP_USE_ORIGIN) != 0;
                tool = session.getBrushTool(item);
                tool.setOperationLabel(null);
                tool.setMaterialLabel(null);
                tool.setBrush(new ClipboardBrush(holder, ignoreAir, useOrigin), "worldedit.brush.clipboard");
                confirm = String.format(
                    "Clipboard brush configured (%s%s).",
                    ignoreAir ? "ignore air" : "with air",
                    useOrigin ? ", origin" : ", centered");
                break;
            }
            case BrushSnapshot.KIND_SPHERE:
            default: {
                if (!checkAnyPermission(player, "worldedit.brush.sphere")) return;
                tool = session.getBrushTool(item);
                tool.setFill(fill);
                tool.setMaterialLabel(matLabel);
                tool.setOperationLabel(null);
                tool.setSize(radius);
                tool.setBrush(hollow ? new HollowSphereBrush() : new SphereBrush(), "worldedit.brush.sphere");
                confirm = String.format("Sphere brush configured (R:%.0f%s).", radius, hollow ? ", hollow" : "");
                break;
            }
        }

        tool.setMask(mask);
        tool.setMaskLabel(maskLabel);
        tool.setRange(range);
        dirtyBrushes.add(player.getUniqueId());
        player.print(confirm);
    }

    // ------------------------------------------------------------------ Helpers

    private Player wrapPlayer(EntityPlayerMP mp) {
        Player raw = mod.wrap(mp);
        Actor actor = WorldEdit.getInstance()
            .getPlatformManager()
            .createProxyActor(raw);
        return actor instanceof Player ? (Player) actor : raw;
    }

    private PlayerPipeline pipelineFor(UUID uuid) {
        return pipelines.computeIfAbsent(uuid, k -> new PlayerPipeline());
    }

    private static boolean checkAnyPermission(Player player, String permissions) {
        if (hasAnyPermission(player, permissions)) {
            return true;
        }
        player.printError("You are not permitted to do that. Are you in the right mode?");
        return false;
    }

    private static boolean hasAnyPermission(Player player, String permissions) {
        for (String perm : permissions.split("\\|")) {
            if (player.hasPermission(perm)) {
                return true;
            }
        }
        return false;
    }

    private static String describeError(WorldEditException e) {
        if (e instanceof EmptyClipboardException) {
            return "Your clipboard is empty. Use //copy or //schem load first.";
        }
        return e.getMessage() != null ? e.getMessage()
            : e.getClass()
                .getSimpleName();
    }

    @Nullable
    private static EntityPlayerMP findPlayer(UUID uuid) {
        MinecraftServer server = FMLCommonHandler.instance()
            .getMinecraftServerInstance();
        if (server == null || server.getConfigurationManager() == null) {
            return null;
        }
        @SuppressWarnings("unchecked")
        List<EntityPlayerMP> players = server.getConfigurationManager().playerEntityList;
        for (EntityPlayerMP mp : players) {
            if (mp != null && uuid.equals(mp.getUniqueID())) {
                return mp;
            }
        }
        return null;
    }

    private void sendClipboardHistory(UUID uuid) {
        EntityPlayerMP mp = findPlayer(uuid);
        if (mp == null || mp.playerNetServerHandler == null || !capablePlayers.contains(uuid)) {
            return;
        }
        WorldEdit we = WorldEdit.getInstance();
        Player player = wrapPlayer(mp);
        LocalSession session = we.getSessionManager()
            .get(player);
        boolean canSave = hasAnyPermission(player, "worldedit.clipboard.save|worldedit.schematic.save");
        List<PacketClipboardHistorySync.EntryMeta> metaList = new ArrayList<PacketClipboardHistorySync.EntryMeta>();
        for (ClipboardHistoryEntry e : session.getClipboardHistory()) {
            metaList.add(
                new PacketClipboardHistorySync.EntryMeta(
                    e.getId(),
                    e.getName(),
                    e.getSizeX(),
                    e.getSizeY(),
                    e.getSizeZ(),
                    e.getNonAirCount(),
                    e.getCreatedAtMs(),
                    e.isFromCut(),
                    e.isPinned()));
        }
        PreviewNetwork.CHANNEL
            .sendTo(new PacketClipboardHistorySync(session.getActiveClipboardHistoryId(), canSave, metaList), mp);
    }

    private void processClipboardHistoryAction(UUID uuid, PacketClipboardHistoryAction msg) {
        EntityPlayerMP mp = findPlayer(uuid);
        if (mp == null || mp.playerNetServerHandler == null) {
            return;
        }
        WorldEdit we = WorldEdit.getInstance();
        Player player = wrapPlayer(mp);
        LocalSession session = we.getSessionManager()
            .get(player);
        final int entryId = msg.getEntryId();
        final boolean overwrite = (msg.getFlags() & PacketClipboardHistoryAction.FLAG_OVERWRITE) != 0;

        try {
            switch (msg.getAction()) {
                case PacketClipboardHistoryAction.ACTION_REQUEST_SYNC:
                    dirtyClipboardHistory.add(uuid);
                    break;
                case PacketClipboardHistoryAction.ACTION_REQUEST_THUMB: {
                    ClipboardHistoryEntry entry = session.getClipboardHistoryEntry(entryId);
                    if (entry == null || executor.isShutdown()) {
                        return;
                    }
                    final ClipboardHolder snapHolder = entry.newFreshHolder();
                    final String snapName = entry.getName();
                    final PlayerPipeline pipeline = pipelineFor(uuid);
                    executor.submit(() -> {
                        try {
                            PreviewSnapshot thumb = PreviewSnapshot
                                .fromClipboardThumbnail(snapHolder, snapHolder.getWorldData(), snapName, entryId);
                            byte[] encoded = PreviewSnapshotCodec.encode(thumb);
                            final byte[][] chunks = PreviewSnapshotCodec.splitIntoChunks(encoded);
                            serverTasks.offer(() -> {
                                for (int i = 0; i < chunks.length; i++) {
                                    pipeline.outboundThumbChunks
                                        .offer(new PacketClipboardThumbChunk(entryId, i, chunks.length, chunks[i]));
                                }
                            });
                        } catch (Throwable t) {
                            logger.log(Level.FINE, "Failed to build clipboard thumbnail " + entryId, t);
                        }
                    });
                    break;
                }
                case PacketClipboardHistoryAction.ACTION_PREVIEW_IN_WORLD: {
                    if (!checkAnyPermission(player, PERM_PREVIEW)) return;
                    ClipboardHistoryEntry entry = session.getClipboardHistoryEntry(entryId);
                    if (entry == null) {
                        player.printError("That clipboard history entry no longer exists.");
                        dirtyClipboardHistory.add(uuid);
                        return;
                    }
                    session.setClipboard(entry.newFreshHolder());
                    session.setClipboardName(entry.getName());
                    session.setActiveClipboardHistoryId(entry.getId());
                    PreviewCommands.activateAtDefaultAnchor(we, player, session, entry.getName());
                    openPreviewGui(player, PreviewSyncHandler.GUI_CONTROL);
                    dirtyClipboardHistory.add(uuid);
                    break;
                }
                case PacketClipboardHistoryAction.ACTION_USE_AS_BRUSH: {
                    ClipboardHistoryEntry entry = session.getClipboardHistoryEntry(entryId);
                    if (entry == null) {
                        player.printError("That clipboard history entry no longer exists.");
                        dirtyClipboardHistory.add(uuid);
                        return;
                    }
                    session.setClipboard(entry.newFreshHolder());
                    session.setClipboardName(entry.getName());
                    session.setActiveClipboardHistoryId(entry.getId());
                    dirtyClipboardHistory.add(uuid);
                    dirtyBrushes.add(uuid);
                    openPreviewGui(player, PreviewSyncHandler.GUI_BRUSH);
                    break;
                }
                case PacketClipboardHistoryAction.ACTION_RENAME_ENTRY:
                    session.renameClipboardHistoryEntry(entryId, msg.getText());
                    dirtyClipboardHistory.add(uuid);
                    break;
                case PacketClipboardHistoryAction.ACTION_TOGGLE_PIN:
                    session.togglePinClipboardHistoryEntry(entryId);
                    dirtyClipboardHistory.add(uuid);
                    break;
                case PacketClipboardHistoryAction.ACTION_DELETE_ENTRY:
                    session.removeClipboardHistoryEntry(entryId);
                    dirtyClipboardHistory.add(uuid);
                    break;
                case PacketClipboardHistoryAction.ACTION_CLEAR_UNPINNED: {
                    int removed = session.clearUnpinnedClipboardHistory();
                    dirtyClipboardHistory.add(uuid);
                    player.print("Cleared " + removed + " unpinned clipboard history item(s).");
                    break;
                }
                case PacketClipboardHistoryAction.ACTION_SAVE_SCHEMATIC: {
                    if (!checkAnyPermission(player, "worldedit.clipboard.save|worldedit.schematic.save")) return;
                    if (we.getOperationScheduler()
                        .hasPendingWork(uuid)) {
                        player.printError(OperationScheduler.STILL_RUNNING);
                        return;
                    }
                    String targetName = msg.getText()
                        .trim();
                    if (targetName.isEmpty()) {
                        player.printError("Enter a schematic name first.");
                        return;
                    }
                    ClipboardHolder saveHolder;
                    if (entryId >= 0) {
                        ClipboardHistoryEntry entry = session.getClipboardHistoryEntry(entryId);
                        if (entry == null) {
                            player.printError("That clipboard history entry no longer exists.");
                            dirtyClipboardHistory.add(uuid);
                            return;
                        }
                        saveHolder = entry.newFreshHolder();
                    } else {
                        ClipboardHolder current = session.getClipboard();
                        // Always save raw copied clipboard without baking preview rotations/flips.
                        saveHolder = new ClipboardHolder(current.getClipboard(), current.getWorldData());
                    }
                    final File saveFile = SchematicCommands.resolveSchematicSaveFile(we, player, targetName);
                    if (saveFile.exists() && !overwrite) {
                        player.printError(
                            "Schematic '" + targetName + "' already exists. Click Overwrite to replace it.");
                        processSchematicListRequest(uuid);
                        return;
                    }
                    if (executor.isShutdown()) {
                        return;
                    }
                    final String displaySaveName = saveFile.getName();
                    executor.submit(() -> {
                        try {
                            final boolean extended = SchematicCommands
                                .writeClipboardToFile(saveHolder, saveFile, false);
                            serverTasks.offer(() -> {
                                EntityPlayerMP target = findPlayer(uuid);
                                if (target == null || target.playerNetServerHandler == null) {
                                    return;
                                }
                                Player p = wrapPlayer(target);
                                p.print("Saved '" + displaySaveName + "'!");
                                if (extended) {
                                    p.printError(
                                        displaySaveName + " has block/item IDs above 65535 (EndlessIDs required).");
                                }
                                processSchematicListRequest(uuid);
                            });
                        } catch (Throwable t) {
                            logger.log(Level.WARNING, "Failed to save schematic " + displaySaveName, t);
                            final String err = t.getMessage() != null ? t.getMessage()
                                : t.getClass()
                                    .getSimpleName();
                            serverTasks.offer(() -> {
                                EntityPlayerMP target = findPlayer(uuid);
                                if (target != null && target.playerNetServerHandler != null) {
                                    wrapPlayer(target).printError("Failed to save schematic: " + err);
                                }
                            });
                        }
                    });
                    break;
                }
                case PacketClipboardHistoryAction.ACTION_RENAME_SCHEMATIC: {
                    if (!checkAnyPermission(player, "worldedit.clipboard.save|worldedit.schematic.save")) return;
                    String oldName = msg.getText()
                        .trim();
                    String newName = msg.getText2()
                        .trim();
                    if (oldName.isEmpty() || newName.isEmpty()) {
                        player.printError("Enter a valid new schematic name.");
                        return;
                    }
                    try {
                        SchematicCommands.FileOpStatus status = SchematicCommands
                            .renameSchematicFile(we, player, oldName, newName, overwrite);
                        switch (status) {
                            case OK:
                                player.print("Renamed '" + oldName + "' to '" + newName + "'.");
                                processSchematicListRequest(uuid);
                                break;
                            case ALREADY_EXISTS:
                                player.printError(
                                    "Schematic '" + newName + "' already exists. Click Overwrite to replace it.");
                                processSchematicListRequest(uuid);
                                break;
                            case SAME_FILE:
                                player.print("Name is unchanged.");
                                break;
                            case NOT_FOUND:
                                player.printError("Schematic '" + oldName + "' was not found.");
                                processSchematicListRequest(uuid);
                                break;
                            default:
                                player.printError("Could not rename schematic.");
                                break;
                        }
                    } catch (java.io.IOException e) {
                        player.printError("Failed to rename schematic: " + e.getMessage());
                    }
                    break;
                }
                default:
                    break;
            }
        } catch (WorldEditException e) {
            player.printError(describeError(e));
        }
    }

    private static final class PlayerPipeline {

        private final AtomicInteger generation = new AtomicInteger();
        private final AtomicInteger brushClipboardGen = new AtomicInteger();
        private final Queue<PacketPreviewChunk> outboundChunks = new ArrayDeque<PacketPreviewChunk>();
        private final Queue<PacketBrushClipboard> outboundBrushChunks = new ArrayDeque<PacketBrushClipboard>();
        private final Queue<PacketClipboardThumbChunk> outboundThumbChunks = new ArrayDeque<PacketClipboardThumbChunk>();
    }
}
