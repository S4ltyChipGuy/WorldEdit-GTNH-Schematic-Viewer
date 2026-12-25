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

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Queue;
import java.util.Set;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Level;
import java.util.logging.Logger;

import javax.annotation.Nullable;

import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;

import com.sk89q.worldedit.forge.WorldEditConfig;
import com.sk89q.worldedit.forge.preview.BrushSnapshot;
import com.sk89q.worldedit.forge.preview.PreviewSnapshot;
import com.sk89q.worldedit.forge.preview.PreviewSnapshotCodec;
import com.sk89q.worldedit.forge.preview.net.PacketBrushAction;
import com.sk89q.worldedit.forge.preview.net.PacketBrushClipboard;
import com.sk89q.worldedit.forge.preview.net.PacketBrushSync;
import com.sk89q.worldedit.forge.preview.net.PreviewNetwork;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.common.network.FMLNetworkEvent;

/**
 * Client-side state manager for live blocky voxel and translucent ghost-block brush previews.
 */
public class ClientBrushManager {

    public enum BrushVisualStyle {
        GRID,
        GHOST,
        GHOST_GRID
    }

    public static final class TargetHit {

        public int x;
        public int y;
        public int z;
    }

    private static final class ChunkBuffer {

        final int revision;
        final byte[][] chunks;
        int received;

        ChunkBuffer(int revision, int totalChunks) {
            this.revision = revision;
            this.chunks = new byte[totalChunks][];
        }
    }

    private static final Logger logger = Logger.getLogger(ClientBrushManager.class.getCanonicalName());
    private static final ClientBrushManager INSTANCE = new ClientBrushManager();
    private static final float[] OPACITY_STEPS = { 0.35F, 0.55F, 0.75F, 0.90F };

    private final Queue<Runnable> clientTasks = new ConcurrentLinkedQueue<Runnable>();
    private final TargetHit reusableHit = new TargetHit();
    private final Map<Integer, PreviewSnapshot> clipboardPreviews = new HashMap<Integer, PreviewSnapshot>();
    private final Map<Integer, ChunkBuffer> clipboardBuffers = new HashMap<Integer, ChunkBuffer>();
    private final AtomicInteger clipboardPreviewGeneration = new AtomicInteger();
    private final ExecutorService decodeExecutor = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "WE-BrushClip-Decoder");
        t.setDaemon(true);
        return t;
    });

    private BrushSnapshot serverSnapshot = BrushSnapshot.EMPTY;
    private BrushVisualStyle visualStyle = styleFromConfig(WorldEditConfig.Cui.defaultBrushVisualStyle);
    private boolean brushPreviewEnabled = WorldEditConfig.Cui.enableBrushPreview;
    private boolean userToggled = false;
    private float ghostOpacity = clampOpacity(WorldEditConfig.Cui.brushGhostOpacity / 100.0F);
    private String lastPattern = "stone";
    private String lastMask = "";

    private ClientBrushManager() {}

    public static ClientBrushManager getInstance() {
        return INSTANCE;
    }

    private static BrushVisualStyle styleFromConfig(int raw) {
        if (raw == 0) {
            return BrushVisualStyle.GRID;
        }
        if (raw == 1) {
            return BrushVisualStyle.GHOST;
        }
        return BrushVisualStyle.GHOST_GRID;
    }

    private static float clampOpacity(float raw) {
        if (Float.isNaN(raw) || raw <= 0.0F) {
            return 0.55F;
        }
        return Math.max(0.15F, Math.min(0.95F, raw));
    }

    private void refreshConfigDefaults() {
        visualStyle = styleFromConfig(WorldEditConfig.Cui.defaultBrushVisualStyle);
        ghostOpacity = clampOpacity(WorldEditConfig.Cui.brushGhostOpacity / 100.0F);
        if (!userToggled) {
            brushPreviewEnabled = WorldEditConfig.Cui.enableBrushPreview;
        }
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
                logger.log(Level.WARNING, "Client brush task failed", e);
            }
        }
    }

    @SubscribeEvent
    public void onClientDisconnect(FMLNetworkEvent.ClientDisconnectionFromServerEvent event) {
        clientTasks.clear();
        clipboardPreviews.clear();
        clipboardBuffers.clear();
        clipboardPreviewGeneration.incrementAndGet();
        serverSnapshot = BrushSnapshot.EMPTY;
        userToggled = false;
        refreshConfigDefaults();
    }

    // ------------------------------------------------------------------ S2C Handler

    public void handleBrushSync(final PacketBrushSync packet) {
        clientTasks.offer(() -> {
            serverSnapshot = packet.getSnapshot();
            Set<Integer> validClipItems = new HashSet<Integer>();
            for (BrushSnapshot.Entry entry : serverSnapshot.getEntries()) {
                if (entry.getBrushKind() == BrushSnapshot.KIND_CLIPBOARD) {
                    validClipItems.add(entry.getItemId());
                }
            }
            if (clipboardPreviews.keySet()
                .retainAll(validClipItems)) {
                clipboardPreviewGeneration.incrementAndGet();
            }
            clipboardBuffers.keySet()
                .retainAll(validClipItems);
        });
    }

    public void handleBrushClipboard(final PacketBrushClipboard packet) {
        clientTasks.offer(() -> {
            final int itemId = packet.getItemId();
            final int total = packet.getTotalChunks();
            final int rev = packet.getRevision();
            if (total <= 0) {
                clipboardBuffers.remove(itemId);
                if (clipboardPreviews.remove(itemId) != null) {
                    clipboardPreviewGeneration.incrementAndGet();
                }
                return;
            }
            int idx = packet.getChunkIndex();
            if (idx < 0 || idx >= total) {
                return;
            }
            ChunkBuffer buf = clipboardBuffers.get(itemId);
            if (buf == null || buf.revision != rev || buf.chunks.length != total) {
                buf = new ChunkBuffer(rev, total);
                clipboardBuffers.put(itemId, buf);
            }
            if (buf.chunks[idx] == null) {
                buf.received++;
            }
            buf.chunks[idx] = packet.getData();
            if (buf.received >= total) {
                clipboardBuffers.remove(itemId);
                final byte[][] completed = buf.chunks;
                decodeExecutor.submit(() -> {
                    try {
                        byte[] payload = PreviewSnapshotCodec.reassembleChunks(completed);
                        final PreviewSnapshot decoded = PreviewSnapshotCodec.decode(payload);
                        clientTasks.offer(() -> {
                            clipboardPreviews.put(itemId, decoded);
                            clipboardPreviewGeneration.incrementAndGet();
                        });
                    } catch (Throwable t) {
                        logger.log(Level.WARNING, "Failed to decode clipboard brush preview for item " + itemId, t);
                    }
                });
            }
        });
    }

    @Nullable
    public PreviewSnapshot getClipboardPreview(int itemId) {
        return clipboardPreviews.get(itemId);
    }

    public int getClipboardPreviewGeneration() {
        return clipboardPreviewGeneration.get();
    }

    // ------------------------------------------------------------------ Held Brush & Raytrace

    @Nullable
    public BrushSnapshot.Entry getHeldBrush(Minecraft mc) {
        if (mc == null || mc.thePlayer == null || serverSnapshot.isEmpty()) {
            return null;
        }
        ItemStack stack = mc.thePlayer.getCurrentEquippedItem();
        if (stack == null || stack.getItem() == null) {
            return null;
        }
        int itemId = Item.getIdFromItem(stack.getItem());
        return serverSnapshot.getForItem(itemId);
    }

    public boolean shouldDefaultToBrushTab(Minecraft mc) {
        return getHeldBrush(mc) != null;
    }

    @Nullable
    public TargetHit traceBrushTarget(Minecraft mc, BrushSnapshot.Entry entry, float partialTicks) {
        if (mc == null || mc.thePlayer == null || mc.theWorld == null || entry == null) {
            return null;
        }
        EntityPlayer player = mc.thePlayer;
        double maxDist = Math.min(
            Math.max(5.0D, entry.getRange()),
            Math.max(128.0D, mc.gameSettings.renderDistanceChunks * 16.0D + 32.0D));

        double posX = player.lastTickPosX + (player.posX - player.lastTickPosX) * partialTicks;
        double posZ = player.lastTickPosZ + (player.posZ - player.lastTickPosZ) * partialTicks;
        double feetY = player.boundingBox != null ? player.boundingBox.minY : (player.posY - player.yOffset);
        double eyeY = feetY + player.getEyeHeight();

        Vec3 look = player.getLook(partialTicks);
        Vec3 start = Vec3.createVectorHelper(posX, eyeY, posZ);
        Vec3 end = Vec3.createVectorHelper(
            posX + look.xCoord * maxDist,
            eyeY + look.yCoord * maxDist,
            posZ + look.zCoord * maxDist);

        MovingObjectPosition hit = mc.theWorld.rayTraceBlocks(start, end, true);
        if (hit == null || hit.typeOfHit != MovingObjectPosition.MovingObjectType.BLOCK) {
            return null;
        }

        int tx = hit.blockX;
        int ty = hit.blockY;
        int tz = hit.blockZ;

        if (entry.getBrushKind() == BrushSnapshot.KIND_LRBUILD && entry.getBlockId() != 0) {
            switch (hit.sideHit) {
                case 0:
                    ty -= 1;
                    break;
                case 1:
                    ty += 1;
                    break;
                case 2:
                    tz -= 1;
                    break;
                case 3:
                    tz += 1;
                    break;
                case 4:
                    tx -= 1;
                    break;
                case 5:
                    tx += 1;
                    break;
                default:
                    break;
            }
        }
        reusableHit.x = tx;
        reusableHit.y = ty;
        reusableHit.z = tz;
        return reusableHit;
    }

    // ------------------------------------------------------------------ State Getters & Toggles

    public BrushSnapshot getServerSnapshot() {
        return serverSnapshot;
    }

    public boolean isBrushPreviewEnabled() {
        return brushPreviewEnabled;
    }

    public void toggleBrushPreview() {
        userToggled = true;
        brushPreviewEnabled = !brushPreviewEnabled;
    }

    public BrushVisualStyle getVisualStyle() {
        return visualStyle;
    }

    public void cycleVisualStyle() {
        if (visualStyle == BrushVisualStyle.GHOST_GRID) {
            visualStyle = BrushVisualStyle.GRID;
        } else if (visualStyle == BrushVisualStyle.GRID) {
            visualStyle = BrushVisualStyle.GHOST;
        } else {
            visualStyle = BrushVisualStyle.GHOST_GRID;
        }
    }

    public float getGhostOpacity() {
        return ghostOpacity;
    }

    public void cycleGhostOpacity() {
        int next = 0;
        for (int i = 0; i < OPACITY_STEPS.length; i++) {
            if (ghostOpacity < OPACITY_STEPS[i] - 0.02F) {
                next = i;
                break;
            }
        }
        ghostOpacity = OPACITY_STEPS[next];
    }

    public String getLastPattern() {
        return lastPattern;
    }

    public void setLastPattern(String lastPattern) {
        this.lastPattern = lastPattern != null ? lastPattern : "";
    }

    public String getLastMask() {
        return lastMask;
    }

    public void setLastMask(String lastMask) {
        this.lastMask = lastMask != null ? lastMask : "";
    }

    // ------------------------------------------------------------------ C2S Actions

    public void requestSync() {
        PreviewNetwork.CHANNEL.sendToServer(
            new PacketBrushAction(PacketBrushAction.ACTION_REQUEST_SYNC, (byte) 0, false, (byte) 0, 0, 0, 0, "", ""));
    }

    public void configureBrush(byte brushKind, boolean hollow, double radius, int height, int range, String pattern,
        String mask) {
        configureBrush(brushKind, hollow, (byte) 0, radius, height, range, pattern, mask);
    }

    public void configureBrush(byte brushKind, boolean hollow, byte flags, double radius, int height, int range,
        String pattern, String mask) {
        setLastPattern(pattern);
        setLastMask(mask);
        PreviewNetwork.CHANNEL.sendToServer(
            new PacketBrushAction(
                PacketBrushAction.ACTION_CONFIGURE,
                brushKind,
                hollow,
                flags,
                radius,
                height,
                range,
                pattern,
                mask));
    }

    public void unbindBrush() {
        PreviewNetwork.CHANNEL.sendToServer(
            new PacketBrushAction(PacketBrushAction.ACTION_UNBIND, (byte) 0, false, (byte) 0, 0, 0, 0, "", ""));
    }

    public void undo() {
        PreviewNetwork.CHANNEL.sendToServer(
            new PacketBrushAction(PacketBrushAction.ACTION_UNDO, (byte) 0, false, (byte) 0, 0, 0, 0, "", ""));
    }
}
