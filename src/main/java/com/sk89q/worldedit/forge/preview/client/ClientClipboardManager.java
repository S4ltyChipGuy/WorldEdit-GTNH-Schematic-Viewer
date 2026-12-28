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

package com.sk89q.worldedit.forge.preview.client;

import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Queue;
import java.util.Set;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.logging.Level;
import java.util.logging.Logger;

import javax.annotation.Nullable;

import com.sk89q.worldedit.forge.preview.PreviewSnapshot;
import com.sk89q.worldedit.forge.preview.PreviewSnapshotCodec;
import com.sk89q.worldedit.forge.preview.SchematicFileEntry;
import com.sk89q.worldedit.forge.preview.net.PacketClipboardHistoryAction;
import com.sk89q.worldedit.forge.preview.net.PacketClipboardHistorySync;
import com.sk89q.worldedit.forge.preview.net.PacketClipboardThumbChunk;
import com.sk89q.worldedit.forge.preview.net.PreviewNetwork;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.common.network.FMLNetworkEvent;

/**
 * Client-side state manager for the session-only wand-copy Clipboard History, 3D thumbnail caching, and
 * {@code .schematic} save/rename helpers.
 */
public class ClientClipboardManager {

    private static final class ThumbBuffer {

        final byte[][] chunks;
        int received;

        ThumbBuffer(int totalChunks) {
            this.chunks = new byte[totalChunks][];
        }
    }

    private static final Logger logger = Logger.getLogger(ClientClipboardManager.class.getCanonicalName());
    private static final ClientClipboardManager INSTANCE = new ClientClipboardManager();

    private final Queue<Runnable> clientTasks = new ConcurrentLinkedQueue<Runnable>();
    private final Map<Integer, PreviewSnapshot> thumbCache = new HashMap<Integer, PreviewSnapshot>();
    private final Map<Integer, ThumbBuffer> thumbBuffers = new HashMap<Integer, ThumbBuffer>();
    private final Set<Integer> requestedThumbs = new HashSet<Integer>();
    private final ExecutorService decodeExecutor = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "WE-ClipThumb-Decoder");
        t.setDaemon(true);
        return t;
    });

    private int activeId = -1;
    private boolean canSaveSchematics = true;
    private List<PacketClipboardHistorySync.EntryMeta> entries = Collections.emptyList();
    private int historyVersion = 0;
    private int thumbVersion = 0;
    private long pendingBrushClipboardTabUntilMs = 0L;

    private ClientClipboardManager() {}

    public static ClientClipboardManager getInstance() {
        return INSTANCE;
    }

    // ------------------------------------------------------------------ Forge Events

    @SubscribeEvent
    public void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.START) {
            return;
        }
        Runnable task;
        while ((task = clientTasks.poll()) != null) {
            try {
                task.run();
            } catch (RuntimeException e) {
                logger.log(Level.WARNING, "Client clipboard task failed", e);
            }
        }
    }

    @SubscribeEvent
    public void onClientDisconnect(FMLNetworkEvent.ClientDisconnectionFromServerEvent event) {
        clientTasks.clear();
        thumbCache.clear();
        thumbBuffers.clear();
        requestedThumbs.clear();
        entries = Collections.emptyList();
        activeId = -1;
        pendingBrushClipboardTabUntilMs = 0L;
        historyVersion++;
        thumbVersion++;
    }

    // ------------------------------------------------------------------ S2C Handlers

    public void handleHistorySync(final PacketClipboardHistorySync packet) {
        clientTasks.offer(() -> {
            activeId = packet.getActiveId();
            canSaveSchematics = packet.canSaveSchematics();
            entries = packet.getEntries();
            Set<Integer> validIds = new HashSet<Integer>();
            for (PacketClipboardHistorySync.EntryMeta e : entries) {
                validIds.add(e.id);
            }
            if (thumbCache.keySet()
                .retainAll(validIds)) {
                thumbVersion++;
            }
            thumbBuffers.keySet()
                .retainAll(validIds);
            requestedThumbs.retainAll(validIds);
            historyVersion++;
        });
    }

    public void handleThumbChunk(final PacketClipboardThumbChunk packet) {
        clientTasks.offer(() -> {
            final int entryId = packet.getEntryId();
            final int total = packet.getTotalChunks();
            if (total <= 0) {
                thumbBuffers.remove(entryId);
                if (thumbCache.remove(entryId) != null) {
                    thumbVersion++;
                }
                return;
            }
            int idx = packet.getChunkIndex();
            if (idx < 0 || idx >= total) {
                return;
            }
            ThumbBuffer buf = thumbBuffers.get(entryId);
            if (buf == null || buf.chunks.length != total) {
                buf = new ThumbBuffer(total);
                thumbBuffers.put(entryId, buf);
            }
            if (buf.chunks[idx] == null) {
                buf.received++;
            }
            buf.chunks[idx] = packet.getData();
            if (buf.received >= total) {
                thumbBuffers.remove(entryId);
                final byte[][] completed = buf.chunks;
                decodeExecutor.submit(() -> {
                    try {
                        byte[] payload = PreviewSnapshotCodec.reassembleChunks(completed);
                        final PreviewSnapshot decoded = PreviewSnapshotCodec.decode(payload);
                        clientTasks.offer(() -> {
                            thumbCache.put(entryId, decoded);
                            thumbVersion++;
                        });
                    } catch (Throwable t) {
                        logger.log(Level.WARNING, "Failed to decode clipboard thumbnail " + entryId, t);
                    }
                });
            }
        });
    }

    // ------------------------------------------------------------------ State Getters

    public int getActiveId() {
        return activeId;
    }

    public boolean canSaveSchematics() {
        return canSaveSchematics;
    }

    public List<PacketClipboardHistorySync.EntryMeta> getEntries() {
        return entries;
    }

    public int getHistoryVersion() {
        return historyVersion;
    }

    public int getThumbVersion() {
        return thumbVersion;
    }

    @Nullable
    public PreviewSnapshot getThumbnail(int entryId) {
        return thumbCache.get(entryId);
    }

    public boolean consumePendingBrushClipboardTab() {
        long until = pendingBrushClipboardTabUntilMs;
        pendingBrushClipboardTabUntilMs = 0L;
        return until > 0L && System.currentTimeMillis() <= until;
    }

    public boolean schematicExists(String candidateName) {
        String norm = normalizeSchemName(candidateName);
        if (norm.isEmpty()) {
            return false;
        }
        for (SchematicFileEntry entry : ClientPreviewManager.getInstance()
            .getSchematics()) {
            if (normalizeSchemName(entry.getRelativeName()).equals(norm)) {
                return true;
            }
        }
        return false;
    }

    public static String normalizeSchemName(String raw) {
        if (raw == null) {
            return "";
        }
        String s = raw.trim()
            .replace('\\', '/');
        if (s.toLowerCase(Locale.ROOT)
            .endsWith(".schematic")) {
            s = s.substring(0, s.length() - ".schematic".length());
        }
        return s.toLowerCase(Locale.ROOT);
    }

    public static String sanitizeSuggestedName(String raw) {
        if (raw == null || raw.trim()
            .isEmpty()) {
            return "my_copy";
        }
        String s = raw.trim()
            .replaceAll("[^A-Za-z0-9_\\-/]", "_")
            .replaceAll("_+", "_");
        while (s.startsWith("_") || s.startsWith("/")) {
            s = s.substring(1);
        }
        while (s.endsWith("_")) {
            s = s.substring(0, s.length() - 1);
        }
        return s.isEmpty() ? "my_copy" : (s.length() > 40 ? s.substring(0, 40) : s);
    }

    // ------------------------------------------------------------------ C2S Actions

    public void requestSync() {
        PreviewNetwork.CHANNEL.sendToServer(
            new PacketClipboardHistoryAction(PacketClipboardHistoryAction.ACTION_REQUEST_SYNC, -1, (byte) 0, "", ""));
    }

    public void requestThumbIfNeeded(int entryId) {
        if (entryId < 0 || thumbCache.containsKey(entryId) || !requestedThumbs.add(entryId)) {
            return;
        }
        PreviewNetwork.CHANNEL.sendToServer(
            new PacketClipboardHistoryAction(
                PacketClipboardHistoryAction.ACTION_REQUEST_THUMB,
                entryId,
                (byte) 0,
                "",
                ""));
    }

    public void previewInWorld(int entryId) {
        ClientPreviewManager.getInstance()
            .beginAwaitingPreview("Loading clipboard preview...");
        PreviewNetwork.CHANNEL.sendToServer(
            new PacketClipboardHistoryAction(
                PacketClipboardHistoryAction.ACTION_PREVIEW_IN_WORLD,
                entryId,
                (byte) 0,
                "",
                ""));
    }

    public void useAsBrush(int entryId) {
        pendingBrushClipboardTabUntilMs = System.currentTimeMillis() + 5000L;
        PreviewNetwork.CHANNEL.sendToServer(
            new PacketClipboardHistoryAction(
                PacketClipboardHistoryAction.ACTION_USE_AS_BRUSH,
                entryId,
                (byte) 0,
                "",
                ""));
    }

    public void renameEntry(int entryId, String newName) {
        PreviewNetwork.CHANNEL.sendToServer(
            new PacketClipboardHistoryAction(
                PacketClipboardHistoryAction.ACTION_RENAME_ENTRY,
                entryId,
                (byte) 0,
                newName,
                ""));
    }

    public void togglePin(int entryId) {
        PreviewNetwork.CHANNEL.sendToServer(
            new PacketClipboardHistoryAction(
                PacketClipboardHistoryAction.ACTION_TOGGLE_PIN,
                entryId,
                (byte) 0,
                "",
                ""));
    }

    public void deleteEntry(int entryId) {
        PreviewNetwork.CHANNEL.sendToServer(
            new PacketClipboardHistoryAction(
                PacketClipboardHistoryAction.ACTION_DELETE_ENTRY,
                entryId,
                (byte) 0,
                "",
                ""));
    }

    public void clearUnpinned() {
        PreviewNetwork.CHANNEL.sendToServer(
            new PacketClipboardHistoryAction(PacketClipboardHistoryAction.ACTION_CLEAR_UNPINNED, -1, (byte) 0, "", ""));
    }

    public void saveSchematic(int entryId, String filename, boolean overwrite) {
        byte flags = overwrite ? PacketClipboardHistoryAction.FLAG_OVERWRITE : 0;
        PreviewNetwork.CHANNEL.sendToServer(
            new PacketClipboardHistoryAction(
                PacketClipboardHistoryAction.ACTION_SAVE_SCHEMATIC,
                entryId,
                flags,
                filename,
                ""));
    }

    public void renameSchematic(String oldName, String newName, boolean overwrite) {
        byte flags = overwrite ? PacketClipboardHistoryAction.FLAG_OVERWRITE : 0;
        PreviewNetwork.CHANNEL.sendToServer(
            new PacketClipboardHistoryAction(
                PacketClipboardHistoryAction.ACTION_RENAME_SCHEMATIC,
                -1,
                flags,
                oldName,
                newName));
    }
}
