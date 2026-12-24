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

import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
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
import com.sk89q.worldedit.forge.preview.net.PacketBrushAction;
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

        public final int x;
        public final int y;
        public final int z;

        TargetHit(int x, int y, int z) {
            this.x = x;
            this.y = y;
            this.z = z;
        }
    }

    private static final Logger logger = Logger.getLogger(ClientBrushManager.class.getCanonicalName());
    private static final ClientBrushManager INSTANCE = new ClientBrushManager();

    private final Queue<Runnable> clientTasks = new ConcurrentLinkedQueue<Runnable>();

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
        serverSnapshot = BrushSnapshot.EMPTY;
        userToggled = false;
        refreshConfigDefaults();
    }

    // ------------------------------------------------------------------ S2C Handler

    public void handleBrushSync(final PacketBrushSync packet) {
        clientTasks.offer(() -> { serverSnapshot = packet.getSnapshot(); });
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
        return new TargetHit(tx, ty, tz);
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
            new PacketBrushAction(PacketBrushAction.ACTION_REQUEST_SYNC, (byte) 0, false, 0, 0, 0, "", ""));
    }

    public void configureBrush(byte brushKind, boolean hollow, double radius, int height, int range, String pattern,
        String mask) {
        setLastPattern(pattern);
        setLastMask(mask);
        PreviewNetwork.CHANNEL.sendToServer(
            new PacketBrushAction(
                PacketBrushAction.ACTION_CONFIGURE,
                brushKind,
                hollow,
                radius,
                height,
                range,
                pattern,
                mask));
    }

    public void unbindBrush() {
        PreviewNetwork.CHANNEL
            .sendToServer(new PacketBrushAction(PacketBrushAction.ACTION_UNBIND, (byte) 0, false, 0, 0, 0, "", ""));
    }

    public void undo() {
        PreviewNetwork.CHANNEL
            .sendToServer(new PacketBrushAction(PacketBrushAction.ACTION_UNDO, (byte) 0, false, 0, 0, 0, "", ""));
    }
}
