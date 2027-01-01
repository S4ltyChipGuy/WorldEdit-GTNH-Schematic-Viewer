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
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.MathHelper;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;

import com.sk89q.worldedit.entity.Player;
import com.sk89q.worldedit.forge.WorldEditConfig;
import com.sk89q.worldedit.forge.preview.SelectionSnapshot;
import com.sk89q.worldedit.forge.preview.net.PacketSelectionAction;
import com.sk89q.worldedit.forge.preview.net.PacketSelectionSync;
import com.sk89q.worldedit.forge.preview.net.PreviewNetwork;

import cpw.mods.fml.common.Loader;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import cpw.mods.fml.common.network.FMLNetworkEvent;

/**
 * Client-side state manager for the native blocky voxel 3D selection CUI, smart live cursor preview, and quick shape
 * actions.
 */
public class ClientSelectionManager {

    public enum VisualStyle {
        GRID,
        TINT,
        BOTH
    }

    public enum FillMode {
        FILLED,
        HOLLOW
    }

    private static final double CURSOR_RAY_DISTANCE = 128.0D;
    private static final Logger logger = Logger.getLogger(ClientSelectionManager.class.getCanonicalName());
    private static final ClientSelectionManager INSTANCE = new ClientSelectionManager();

    private final Queue<Runnable> clientTasks = new ConcurrentLinkedQueue<Runnable>();
    private final boolean externalCuiPresent;

    private SelectionSnapshot serverSnapshot;
    private VisualStyle visualStyle = styleFromConfig(WorldEditConfig.Cui.defaultVisualStyle);
    private FillMode fillMode = FillMode.FILLED;
    private boolean liveCursorEnabled = WorldEditConfig.Cui.liveCursorPreview;
    private boolean nativeCuiEnabled;
    private boolean userToggledCui = false;
    private String lastPattern = "";
    private int lastCursorX;
    private int lastCursorY;
    private int lastCursorZ;
    private boolean hasCursorTarget;
    private SelectionSnapshot cachedLiveBaseSnapshot;
    private int cachedLiveX;
    private int cachedLiveY;
    private int cachedLiveZ;
    private SelectionSnapshot cachedLiveResult;

    private ClientSelectionManager() {
        this.externalCuiPresent = detectExternalCui();
        refreshConfigDefaults();
    }

    public static ClientSelectionManager getInstance() {
        return INSTANCE;
    }

    private static boolean detectExternalCui() {
        return Loader.isModLoaded("worldeditcui") || Loader.isModLoaded("wecui") || Loader.isModLoaded("WorldEditCUI");
    }

    private static VisualStyle styleFromConfig(int raw) {
        if (raw == 0) {
            return VisualStyle.GRID;
        }
        if (raw == 1) {
            return VisualStyle.TINT;
        }
        return VisualStyle.BOTH;
    }

    private void refreshConfigDefaults() {
        visualStyle = styleFromConfig(WorldEditConfig.Cui.defaultVisualStyle);
        liveCursorEnabled = WorldEditConfig.Cui.liveCursorPreview;
        if (!userToggledCui) {
            nativeCuiEnabled = WorldEditConfig.Cui.enableNativeCui
                && !(WorldEditConfig.Cui.autoHideIfExternalCui && externalCuiPresent);
        }
    }

    private void clearLiveCache() {
        cachedLiveBaseSnapshot = null;
        cachedLiveResult = null;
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
                logger.log(Level.WARNING, "Client selection task failed", e);
            }
        }
    }

    @SubscribeEvent
    public void onClientDisconnect(FMLNetworkEvent.ClientDisconnectionFromServerEvent event) {
        clientTasks.clear();
        serverSnapshot = null;
        hasCursorTarget = false;
        clearLiveCache();
        userToggledCui = false;
        refreshConfigDefaults();
    }

    // ------------------------------------------------------------------ S2C Handler

    public void handleSelectionSync(final PacketSelectionSync packet) {
        clientTasks.offer(() -> {
            serverSnapshot = packet.getSnapshot();
            clearLiveCache();
        });
    }

    public boolean hasDefinedServerSelection() {
        return serverSnapshot != null && serverSnapshot.isDefined();
    }

    // ------------------------------------------------------------------ Wand & Cursor Helpers

    public boolean isHoldingWand(@Nullable EntityPlayer player) {
        if (player == null) {
            return false;
        }
        ItemStack stack = player.getCurrentEquippedItem();
        if (stack == null || stack.getItem() == null) {
            return false;
        }
        int wandId = WorldEditConfig.Tools.wandItem;
        if (wandId <= 0 || Item.getIdFromItem(stack.getItem()) != wandId) {
            return false;
        }
        if (!WorldEditConfig.Tools.requireWandTag) {
            return true;
        }
        return stack.hasTagCompound() && Player.SELECTION_WAND.equals(
            stack.getTagCompound()
                .getString(Player.WAND_TAG));
    }

    public boolean shouldDefaultToShapesTab(Minecraft mc) {
        if (isHoldingWand(mc.thePlayer)) {
            return true;
        }
        return serverSnapshot != null && (serverSnapshot.hasPrimary() || serverSnapshot.isDefined())
            && mc.theWorld != null
            && serverSnapshot.getDimensionId() == mc.theWorld.provider.dimensionId;
    }

    public boolean isShowingLiveCursor(Minecraft mc) {
        if (!liveCursorEnabled || serverSnapshot == null || !serverSnapshot.hasPrimary() || mc.thePlayer == null) {
            return false;
        }
        if (!serverSnapshot.isDefined()) {
            return true;
        }
        byte mode = serverSnapshot.getMode();
        return isHoldingWand(mc.thePlayer)
            && (mode == SelectionSnapshot.MODE_EXTEND || mode == SelectionSnapshot.MODE_POLY
                || mode == SelectionSnapshot.MODE_CONVEX);
    }

    @Nullable
    public SelectionSnapshot getEffectiveSnapshot(Minecraft mc, float partialTicks) {
        if (serverSnapshot == null || mc.theWorld == null || mc.thePlayer == null) {
            hasCursorTarget = false;
            return null;
        }
        if (serverSnapshot.getDimensionId() != mc.theWorld.provider.dimensionId) {
            hasCursorTarget = false;
            return null;
        }
        if (!isShowingLiveCursor(mc)) {
            hasCursorTarget = false;
            return serverSnapshot;
        }
        computeSmartCursorTarget(mc, partialTicks);
        hasCursorTarget = true;
        if (cachedLiveResult != null && cachedLiveBaseSnapshot == serverSnapshot
            && cachedLiveX == lastCursorX
            && cachedLiveY == lastCursorY
            && cachedLiveZ == lastCursorZ) {
            return cachedLiveResult;
        }
        cachedLiveBaseSnapshot = serverSnapshot;
        cachedLiveX = lastCursorX;
        cachedLiveY = lastCursorY;
        cachedLiveZ = lastCursorZ;
        cachedLiveResult = serverSnapshot.withLiveCursor(lastCursorX, lastCursorY, lastCursorZ);
        return cachedLiveResult;
    }

    private void computeSmartCursorTarget(Minecraft mc, float partialTicks) {
        if (mc.objectMouseOver != null && mc.objectMouseOver.typeOfHit == MovingObjectPosition.MovingObjectType.BLOCK) {
            lastCursorX = mc.objectMouseOver.blockX;
            lastCursorY = mc.objectMouseOver.blockY;
            lastCursorZ = mc.objectMouseOver.blockZ;
            return;
        }
        EntityPlayer player = mc.thePlayer;
        EntityLivingBase view = mc.renderViewEntity != null ? mc.renderViewEntity : player;
        Vec3 start = view.getPosition(partialTicks);
        Vec3 look = view.getLook(partialTicks);
        Vec3 end = start.addVector(
            look.xCoord * CURSOR_RAY_DISTANCE,
            look.yCoord * CURSOR_RAY_DISTANCE,
            look.zCoord * CURSOR_RAY_DISTANCE);
        MovingObjectPosition hit = mc.theWorld.rayTraceBlocks(start, end, false);
        if (hit != null && hit.typeOfHit == MovingObjectPosition.MovingObjectType.BLOCK) {
            lastCursorX = hit.blockX;
            lastCursorY = hit.blockY;
            lastCursorZ = hit.blockZ;
        } else {
            double posX = player.lastTickPosX + (player.posX - player.lastTickPosX) * partialTicks;
            double posZ = player.lastTickPosZ + (player.posZ - player.lastTickPosZ) * partialTicks;
            double feetY = player.boundingBox != null ? player.boundingBox.minY : (player.posY - player.yOffset);
            lastCursorX = MathHelper.floor_double(posX);
            lastCursorY = MathHelper.floor_double(feetY);
            lastCursorZ = MathHelper.floor_double(posZ);
        }
    }

    // ------------------------------------------------------------------ State Getters & Toggles

    @Nullable
    public SelectionSnapshot getServerSnapshot() {
        return serverSnapshot;
    }

    public boolean isExternalCuiPresent() {
        return externalCuiPresent;
    }

    public boolean isNativeCuiEnabled() {
        return nativeCuiEnabled;
    }

    public void toggleNativeCui() {
        userToggledCui = true;
        nativeCuiEnabled = !nativeCuiEnabled;
    }

    public VisualStyle getVisualStyle() {
        return visualStyle;
    }

    public void cycleVisualStyle() {
        if (visualStyle == VisualStyle.BOTH) {
            visualStyle = VisualStyle.GRID;
        } else if (visualStyle == VisualStyle.GRID) {
            visualStyle = VisualStyle.TINT;
        } else {
            visualStyle = VisualStyle.BOTH;
        }
    }

    public FillMode getFillMode() {
        return fillMode;
    }

    public void toggleFillMode() {
        fillMode = fillMode == FillMode.FILLED ? FillMode.HOLLOW : FillMode.FILLED;
    }

    public boolean isLiveCursorEnabled() {
        return liveCursorEnabled;
    }

    public void toggleLiveCursor() {
        liveCursorEnabled = !liveCursorEnabled;
    }

    public String getLastPattern() {
        return lastPattern;
    }

    public void setLastPattern(String pattern) {
        this.lastPattern = pattern != null ? pattern : "";
    }

    public boolean hasCursorTarget() {
        return hasCursorTarget;
    }

    public int getLastCursorX() {
        return lastCursorX;
    }

    public int getLastCursorY() {
        return lastCursorY;
    }

    public int getLastCursorZ() {
        return lastCursorZ;
    }

    // ------------------------------------------------------------------ C2S Actions

    public void requestSync() {
        PreviewNetwork.CHANNEL
            .sendToServer(new PacketSelectionAction(PacketSelectionAction.ACTION_REQUEST_SYNC, (byte) 0, false, ""));
    }

    public void setMode(byte mode) {
        PreviewNetwork.CHANNEL
            .sendToServer(new PacketSelectionAction(PacketSelectionAction.ACTION_SET_MODE, mode, false, ""));
    }

    public void fill(String pattern) {
        setLastPattern(pattern);
        PreviewNetwork.CHANNEL
            .sendToServer(new PacketSelectionAction(PacketSelectionAction.ACTION_FILL, (byte) 0, false, pattern));
    }

    public void hollow(String pattern) {
        setLastPattern(pattern);
        PreviewNetwork.CHANNEL
            .sendToServer(new PacketSelectionAction(PacketSelectionAction.ACTION_HOLLOW, (byte) 0, true, pattern));
    }

    public void clearToAir() {
        PreviewNetwork.CHANNEL
            .sendToServer(new PacketSelectionAction(PacketSelectionAction.ACTION_CLEAR, (byte) 0, false, "air"));
    }

    public void undo() {
        PreviewNetwork.CHANNEL
            .sendToServer(new PacketSelectionAction(PacketSelectionAction.ACTION_UNDO, (byte) 0, false, ""));
    }

    public void deselect() {
        PreviewNetwork.CHANNEL
            .sendToServer(new PacketSelectionAction(PacketSelectionAction.ACTION_DESELECT, (byte) 0, false, ""));
    }

    public void copyToPreview3D() {
        ClientPreviewManager.getInstance()
            .copySelectionAndPreview();
    }
}
