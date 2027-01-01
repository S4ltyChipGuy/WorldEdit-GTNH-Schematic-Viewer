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

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.logging.Level;
import java.util.logging.Logger;

import net.minecraft.block.Block;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.renderer.GLAllocation;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.RenderBlocks;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.entity.RenderItem;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.IIcon;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.client.event.RenderWorldLastEvent;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GLContext;

import com.sk89q.worldedit.forge.KeyHandler;
import com.sk89q.worldedit.forge.WorldEditConfig;
import com.sk89q.worldedit.forge.preview.BrushSnapshot;
import com.sk89q.worldedit.forge.preview.PreviewSnapshot;
import com.sk89q.worldedit.forge.preview.SelectionSnapshot;
import com.sk89q.worldedit.forge.preview.VoxelShellBuilder;
import com.sk89q.worldedit.forge.preview.VoxelShellBuilder.VoxelShell;
import com.sk89q.worldedit.forge.preview.client.ClientBrushManager.BrushVisualStyle;
import com.sk89q.worldedit.forge.preview.client.ClientBrushManager.TargetHit;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;

/**
 * Renders the automatic live blocky-voxel and translucent textured ghost-block preview for bound WorldEdit brushes
 * and long-range build tools, plus a compact HUD badge with the real 2D block icon and parameters.
 */
public class BrushRenderer {

    private static final Logger logger = Logger.getLogger(BrushRenderer.class.getCanonicalName());
    private static final double EPS = 0.005D;
    private static final int TESS_BATCH_SIZE = 8192;
    private static final RenderItem ITEM_RENDERER = new RenderItem();
    private static final float[] COLOR_SMOOTH = { 0.30F, 0.72F, 1.00F };
    private static final float[] COLOR_GRAVITY = { 1.00F, 0.76F, 0.18F };
    private static final float[] COLOR_EXTINGUISH = { 1.00F, 0.42F, 0.16F };
    private static final float[] COLOR_BUTCHER = { 1.00F, 0.25F, 0.28F };
    private static final float[] COLOR_CLIPBOARD = { 0.22F, 0.92F, 0.95F };
    private static final float[] COLOR_HOLLOW = { 0.68F, 0.48F, 1.00F };
    private static final float[] COLOR_DEFAULT = { 0.24F, 0.92F, 0.62F };

    private final List<PreviewRenderSection> clipSections = new ArrayList<PreviewRenderSection>();
    private final Set<Integer> brokenRenderBlockIds = new HashSet<Integer>();
    private PreviewSnapshot cachedClipSnapshot;
    private int cachedClipGen = -1;
    private PreviewBlockAccess cachedClipAccess;
    private RenderBlocks cachedClipRenderBlocks;

    private BrushSnapshot.Entry lastEntry;
    private String lastCacheKey;
    private int lastMaxSurface = -1;
    private float lastCompiledOpacity = -1.0F;
    private VoxelShell cachedShell = VoxelShell.EMPTY;
    private boolean cachedHasTextureList = false;
    private int displayListBase = -1;
    private boolean hasLists = false;
    private TargetHit lastTarget;
    private int cachedIconBlockId = -1;
    private int cachedIconBlockMeta = -1;
    private ItemStack cachedIconStack;

    @SubscribeEvent
    public void onRenderWorldLast(RenderWorldLastEvent event) {
        Minecraft mc = Minecraft.getMinecraft();
        ClientBrushManager manager = ClientBrushManager.getInstance();

        if (mc.theWorld == null || mc.renderViewEntity == null) {
            disposeLists();
            disposeClipSections();
            lastEntry = null;
            lastCacheKey = null;
            lastTarget = null;
            cachedShell = VoxelShell.EMPTY;
            return;
        }

        BrushSnapshot.Entry entry = manager.getHeldBrush(mc);
        if (entry == null) {
            disposeLists();
            disposeClipSections();
            lastEntry = null;
            lastCacheKey = null;
            lastTarget = null;
            cachedShell = VoxelShell.EMPTY;
            return;
        }

        TargetHit target = manager.traceBrushTarget(mc, entry, event.partialTicks);
        lastTarget = target;

        if (!manager.isBrushPreviewEnabled() || target == null) {
            return;
        }

        // Clipboard brush with real 3D block preview data
        if (entry.getBrushKind() == BrushSnapshot.KIND_CLIPBOARD) {
            PreviewSnapshot clipSnap = manager.getClipboardPreview(entry.getItemId());
            if (clipSnap != null && clipSnap.isBlocksIncluded()) {
                renderClipboardBlocks(mc, manager, entry, clipSnap, target, event.partialTicks);
                return;
            }
        }
        disposeClipSections();

        int maxSurface = WorldEditConfig.Cui.maxVoxelSurfaceBlocks;
        float opacity = manager.getGhostOpacity();
        if (hasLists && (displayListBase <= 0 || !GL11.glIsList(displayListBase))) {
            hasLists = false;
            displayListBase = -1;
            lastCacheKey = null;
        }
        boolean opacityChanged = Math.abs(opacity - lastCompiledOpacity) > 0.005F;
        if (entry != lastEntry || maxSurface != lastMaxSurface || opacityChanged || lastCacheKey == null) {
            String cacheKey = entry.getGeometryCacheKey();
            lastEntry = entry;
            if (!cacheKey.equals(lastCacheKey) || maxSurface != lastMaxSurface || opacityChanged) {
                lastCacheKey = cacheKey;
                lastMaxSurface = maxSurface;
                lastCompiledOpacity = opacity;
                try {
                    SelectionSnapshot rel = entry.toRelativeSelectionSnapshot();
                    cachedShell = rel.isDefined() ? VoxelShellBuilder.build(rel, maxSurface) : VoxelShell.EMPTY;
                    compileLists(entry, cachedShell, opacity);
                } catch (Throwable t) {
                    logger.log(Level.WARNING, "Failed to rebuild brush voxel preview", t);
                    disposeLists();
                    cachedShell = VoxelShell.EMPTY;
                }
            }
        }

        if (!hasLists || cachedShell.count <= 0) {
            return;
        }

        EntityLivingBase view = mc.renderViewEntity;
        double camX = view.lastTickPosX + (view.posX - view.lastTickPosX) * event.partialTicks;
        double camY = view.lastTickPosY + (view.posY - view.lastTickPosY) * event.partialTicks;
        double camZ = view.lastTickPosZ + (view.posZ - view.lastTickPosZ) * event.partialTicks;

        BrushVisualStyle style = manager.getVisualStyle();
        float[] rgb = colorFor(entry);
        float r = rgb[0];
        float g = rgb[1];
        float b = rgb[2];
        boolean hasGL14 = GLContext.getCapabilities().OpenGL14;

        GL11.glPushMatrix();
        GL11.glPushAttrib(
            GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT
                | GL11.GL_DEPTH_BUFFER_BIT
                | GL11.GL_LINE_BIT
                | GL11.GL_POLYGON_BIT);
        try {
            GL11.glTranslated(target.x - camX, target.y - camY, target.z - camZ);
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glDisable(GL11.GL_FOG);
            GL11.glDisable(GL11.GL_CULL_FACE);

            // 1) Translucent ghost block texture (baked vertex alpha, zero GL_CONSTANT_ALPHA quirk) OR voxel tint
            if (style == BrushVisualStyle.GHOST || style == BrushVisualStyle.GHOST_GRID) {
                if (cachedHasTextureList) {
                    OpenGlHelper.setActiveTexture(OpenGlHelper.lightmapTexUnit);
                    GL11.glDisable(GL11.GL_TEXTURE_2D);
                    OpenGlHelper.setActiveTexture(OpenGlHelper.defaultTexUnit);
                    GL11.glEnable(GL11.GL_TEXTURE_2D);
                    mc.getTextureManager()
                        .bindTexture(TextureMap.locationBlocksTexture);
                    GL11.glTexEnvi(GL11.GL_TEXTURE_ENV, GL11.GL_TEXTURE_ENV_MODE, GL11.GL_MODULATE);
                    RenderHelper.disableStandardItemLighting();
                    GL11.glDisable(GL11.GL_LIGHTING);
                    GL11.glDisable(GL11.GL_FOG);
                    GL11.glEnable(GL11.GL_ALPHA_TEST);
                    GL11.glAlphaFunc(GL11.GL_GREATER, 0.1F);
                    GL11.glEnable(GL11.GL_DEPTH_TEST);
                    GL11.glDepthFunc(GL11.GL_LEQUAL);
                    GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);

                    // Depth pre-pass without polygon offset avoids depth mismatch against the color pass.
                    GL11.glDisable(GL11.GL_POLYGON_OFFSET_FILL);
                    GL11.glPolygonOffset(0.0F, 0.0F);
                    GL11.glDisable(GL11.GL_BLEND);
                    GL11.glColorMask(false, false, false, false);
                    GL11.glDepthMask(true);
                    GL11.glCallList(displayListBase);

                    GL11.glColorMask(true, true, true, true);
                    GL11.glDepthMask(false);
                    GL11.glEnable(GL11.GL_BLEND);
                    OpenGlHelper.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO);
                    GL11.glEnable(GL11.GL_POLYGON_OFFSET_FILL);
                    GL11.glPolygonOffset(-1.0F, -1.0F);
                    GL11.glCallList(displayListBase);

                    GL11.glPolygonOffset(0.0F, 0.0F);
                    GL11.glDisable(GL11.GL_POLYGON_OFFSET_FILL);
                } else {
                    GL11.glDisable(GL11.GL_TEXTURE_2D);
                    GL11.glEnable(GL11.GL_BLEND);
                    GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
                    GL11.glDepthMask(false);
                    GL11.glEnable(GL11.GL_DEPTH_TEST);
                    GL11.glDepthFunc(GL11.GL_LEQUAL);
                    GL11.glColor4f(r, g, b, entry.isHollow() ? 0.24F : 0.18F);
                    GL11.glCallList(displayListBase + 1);
                }
            }

            // 2) Crisp block-aligned wireframe grid (subtle on ghost textures so real blocks pop cleanly)
            if (style == BrushVisualStyle.GRID || style == BrushVisualStyle.GHOST_GRID) {
                GL11.glDisable(GL11.GL_TEXTURE_2D);
                GL11.glEnable(GL11.GL_BLEND);
                GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
                GL11.glDepthMask(false);

                boolean subtleGhostGrid = (style == BrushVisualStyle.GHOST_GRID && cachedHasTextureList);
                GL11.glEnable(GL11.GL_DEPTH_TEST);
                GL11.glDepthFunc(GL11.GL_LEQUAL);
                if (subtleGhostGrid) {
                    GL11.glLineWidth(1.0F);
                    GL11.glColor4f(r, g, b, 0.30F);
                    GL11.glCallList(displayListBase + 2);
                } else {
                    GL11.glLineWidth(2.0F);
                    GL11.glColor4f(r, g, b, 0.85F);
                    GL11.glCallList(displayListBase + 2);

                    GL11.glDisable(GL11.GL_DEPTH_TEST);
                    GL11.glLineWidth(1.0F);
                    GL11.glColor4f(r, g, b, 0.22F);
                    GL11.glCallList(displayListBase + 2);
                }

                // Gold highlight around the aimed center block (0, 0, 0)
                GL11.glDisable(GL11.GL_DEPTH_TEST);
                GL11.glLineWidth(2.2F);
                GL11.glColor4f(1.0F, 0.85F, 0.18F, 0.90F);
                emitBoxLines(Tessellator.instance, 0, 0, 0, 1);
            }
        } finally {
            GL11.glPolygonOffset(0.0F, 0.0F);
            GL11.glDisable(GL11.GL_POLYGON_OFFSET_FILL);
            GL11.glColorMask(true, true, true, true);
            GL11.glLineWidth(1.0F);
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            GL11.glDepthMask(true);
            GL11.glDepthFunc(GL11.GL_LEQUAL);
            GL11.glEnable(GL11.GL_DEPTH_TEST);
            GL11.glEnable(GL11.GL_CULL_FACE);
            GL11.glEnable(GL11.GL_TEXTURE_2D);
            if (hasGL14) {
                GL14.glBlendColor(1.0F, 1.0F, 1.0F, 1.0F);
            }
            OpenGlHelper.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO);
            GL11.glDisable(GL11.GL_BLEND);
            OpenGlHelper.setActiveTexture(OpenGlHelper.defaultTexUnit);
            GL11.glPopAttrib();
            GL11.glPopMatrix();
        }
    }

    private void renderClipboardBlocks(Minecraft mc, ClientBrushManager manager, BrushSnapshot.Entry entry,
        PreviewSnapshot clipSnap, TargetHit target, float partialTicks) {
        int clipGen = manager.getClipboardPreviewGeneration();
        if (clipSnap != cachedClipSnapshot || clipGen != cachedClipGen) {
            rebuildClipSections(clipSnap);
            cachedClipSnapshot = clipSnap;
            cachedClipGen = clipGen;
        }

        EntityLivingBase view = mc.renderViewEntity;
        double camX = view.lastTickPosX + (view.posX - view.lastTickPosX) * partialTicks;
        double camY = view.lastTickPosY + (view.posY - view.lastTickPosY) * partialTicks;
        double camZ = view.lastTickPosZ + (view.posZ - view.lastTickPosZ) * partialTicks;

        double ox = target.x + entry.getClipOffsetX() - camX;
        double oy = target.y + entry.getClipOffsetY() - camY;
        double oz = target.z + entry.getClipOffsetZ() - camZ;

        // Compile dirty or invalidated sections lazily (fast budget)
        if (cachedClipAccess != null && cachedClipRenderBlocks != null) {
            long deadline = System.nanoTime() + 6L * 1000L * 1000L;
            for (PreviewRenderSection section : clipSections) {
                section.invalidateListIfMissing();
                if (section.isDirty()) {
                    try {
                        section.compile(cachedClipAccess, cachedClipRenderBlocks, brokenRenderBlockIds);
                    } catch (Throwable t) {
                        logger.log(Level.FINE, "Failed compiling clipboard brush section", t);
                    }
                    if (System.nanoTime() >= deadline) {
                        break;
                    }
                }
            }
        }

        BrushVisualStyle style = manager.getVisualStyle();
        float opacity = manager.getGhostOpacity();
        boolean hasGL14 = GLContext.getCapabilities().OpenGL14;

        GL11.glPushMatrix();
        GL11.glPushAttrib(
            GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT
                | GL11.GL_DEPTH_BUFFER_BIT
                | GL11.GL_LINE_BIT
                | GL11.GL_POLYGON_BIT);
        try {
            GL11.glTranslated(ox, oy, oz);
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glDisable(GL11.GL_FOG);
            GL11.glDisable(GL11.GL_CULL_FACE);

            if ((style == BrushVisualStyle.GHOST || style == BrushVisualStyle.GHOST_GRID) && !clipSections.isEmpty()) {
                OpenGlHelper.setActiveTexture(OpenGlHelper.lightmapTexUnit);
                GL11.glDisable(GL11.GL_TEXTURE_2D);
                OpenGlHelper.setActiveTexture(OpenGlHelper.defaultTexUnit);
                GL11.glEnable(GL11.GL_TEXTURE_2D);
                mc.getTextureManager()
                    .bindTexture(TextureMap.locationBlocksTexture);
                GL11.glTexEnvi(GL11.GL_TEXTURE_ENV, GL11.GL_TEXTURE_ENV_MODE, GL11.GL_MODULATE);
                RenderHelper.disableStandardItemLighting();
                GL11.glDisable(GL11.GL_LIGHTING);
                GL11.glDisable(GL11.GL_FOG);
                GL11.glEnable(GL11.GL_ALPHA_TEST);
                GL11.glAlphaFunc(GL11.GL_GREATER, 0.1F);
                GL11.glEnable(GL11.GL_DEPTH_TEST);
                GL11.glDepthFunc(GL11.GL_LEQUAL);
                GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);

                if (hasGL14) {
                    // Depth pre-pass (pass 0 only, polygon offset OFF) prevents internal overdraw.
                    GL11.glDisable(GL11.GL_POLYGON_OFFSET_FILL);
                    GL11.glPolygonOffset(0.0F, 0.0F);
                    GL11.glDisable(GL11.GL_BLEND);
                    GL11.glColorMask(false, false, false, false);
                    GL11.glDepthMask(true);
                    drawClipPass(0);

                    GL11.glColorMask(true, true, true, true);
                    GL11.glDepthMask(false);
                    GL11.glEnable(GL11.GL_BLEND);
                    OpenGlHelper.glBlendFunc(
                        GL11.GL_CONSTANT_ALPHA,
                        GL11.GL_ONE_MINUS_CONSTANT_ALPHA,
                        GL11.GL_ONE,
                        GL11.GL_ZERO);
                    GL14.glBlendColor(1.0F, 1.0F, 1.0F, opacity);
                    GL11.glEnable(GL11.GL_POLYGON_OFFSET_FILL);
                    GL11.glPolygonOffset(-1.0F, -1.0F);
                    drawClipPass(0);
                    drawClipPass(1);
                } else {
                    GL11.glDisable(GL11.GL_BLEND);
                    GL11.glColorMask(true, true, true, true);
                    GL11.glDepthMask(true);
                    GL11.glEnable(GL11.GL_POLYGON_OFFSET_FILL);
                    GL11.glPolygonOffset(-1.0F, -1.0F);
                    drawClipPass(0);

                    GL11.glDepthMask(false);
                    GL11.glEnable(GL11.GL_BLEND);
                    OpenGlHelper.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO);
                    drawClipPass(1);
                }
                GL11.glPolygonOffset(0.0F, 0.0F);
                GL11.glDisable(GL11.GL_POLYGON_OFFSET_FILL);
            }

            // Clean outer cyan bounding box (no noisy inner voxel grid over real 3D blocks)
            GL11.glDisable(GL11.GL_TEXTURE_2D);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            GL11.glDepthMask(false);
            GL11.glEnable(GL11.GL_DEPTH_TEST);
            GL11.glDepthFunc(GL11.GL_LEQUAL);
            GL11.glLineWidth(style == BrushVisualStyle.GRID ? 2.0F : 1.4F);
            GL11.glColor4f(COLOR_CLIPBOARD[0], COLOR_CLIPBOARD[1], COLOR_CLIPBOARD[2], 0.80F);
            emitRectBoxLines(
                Tessellator.instance,
                0,
                0,
                0,
                clipSnap.getSizeX(),
                clipSnap.getSizeY(),
                clipSnap.getSizeZ());

            // Gold aimed marker in world target coords
            GL11.glPopMatrix();
            GL11.glPushMatrix();
            GL11.glTranslated(target.x - camX, target.y - camY, target.z - camZ);
            GL11.glDisable(GL11.GL_DEPTH_TEST);
            GL11.glLineWidth(2.2F);
            GL11.glColor4f(1.0F, 0.85F, 0.18F, 0.90F);
            emitBoxLines(Tessellator.instance, 0, 0, 0, 1);
        } finally {
            GL11.glPolygonOffset(0.0F, 0.0F);
            GL11.glDisable(GL11.GL_POLYGON_OFFSET_FILL);
            GL11.glColorMask(true, true, true, true);
            GL11.glLineWidth(1.0F);
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            GL11.glDepthMask(true);
            GL11.glDepthFunc(GL11.GL_LEQUAL);
            GL11.glEnable(GL11.GL_DEPTH_TEST);
            GL11.glEnable(GL11.GL_CULL_FACE);
            GL11.glEnable(GL11.GL_TEXTURE_2D);
            if (hasGL14) {
                GL14.glBlendColor(1.0F, 1.0F, 1.0F, 1.0F);
            }
            OpenGlHelper.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO);
            GL11.glDisable(GL11.GL_BLEND);
            OpenGlHelper.setActiveTexture(OpenGlHelper.defaultTexUnit);
            GL11.glPopAttrib();
            GL11.glPopMatrix();
        }
    }

    private void drawClipPass(int pass) {
        for (PreviewRenderSection section : clipSections) {
            section.renderPass(pass);
        }
    }

    private void rebuildClipSections(PreviewSnapshot snapshot) {
        disposeClipSections();
        if (!snapshot.isBlocksIncluded()) {
            return;
        }
        int sx = snapshot.getSizeX();
        int sy = snapshot.getSizeY();
        int sz = snapshot.getSizeZ();
        int secX = (sx + 15) >> 4;
        int secY = (sy + 15) >> 4;
        int secZ = (sz + 15) >> 4;
        boolean[] nonEmpty = new boolean[secX * secY * secZ];
        if (snapshot.isSparse()) {
            int secIdx = 0;
            for (int syi = 0; syi < secY; syi++) {
                for (int szi = 0; szi < secZ; szi++) {
                    for (int sxi = 0; sxi < secX; sxi++) {
                        nonEmpty[secIdx++] = snapshot.hasNonEmptySection(sxi, syi, szi);
                    }
                }
            }
        } else {
            int idx = 0;
            for (int ly = 0; ly < sy; ly++) {
                int syBase = (ly >> 4) * secZ * secX;
                for (int lz = 0; lz < sz; lz++) {
                    int szBase = syBase + (lz >> 4) * secX;
                    for (int lx = 0; lx < sx; lx++) {
                        if (snapshot.getPaletteIndexLinear(idx++) != 0) {
                            nonEmpty[szBase + (lx >> 4)] = true;
                        }
                    }
                }
            }
        }
        cachedClipAccess = new PreviewBlockAccess(snapshot, ClientPreviewManager.LayerMode.ALL, 0);
        cachedClipRenderBlocks = new RenderBlocks(cachedClipAccess);
        int secIdx = 0;
        for (int syi = 0; syi < secY; syi++) {
            int y = syi << 4;
            int h = Math.min(16, sy - y);
            for (int szi = 0; szi < secZ; szi++) {
                int z = szi << 4;
                int d = Math.min(16, sz - z);
                for (int sxi = 0; sxi < secX; sxi++) {
                    if (nonEmpty[secIdx++]) {
                        int x = sxi << 4;
                        int w = Math.min(16, sx - x);
                        clipSections.add(new PreviewRenderSection(x, y, z, w, h, d));
                    }
                }
            }
        }
    }

    private void disposeClipSections() {
        for (PreviewRenderSection section : clipSections) {
            section.dispose();
        }
        clipSections.clear();
        cachedClipSnapshot = null;
        cachedClipGen = -1;
        cachedClipAccess = null;
        cachedClipRenderBlocks = null;
    }

    private static void emitRectBoxLines(Tessellator t, int bx, int by, int bz, int sx, int sy, int sz) {
        double e = 0.015D;
        double x0 = bx - e;
        double y0 = by - e;
        double z0 = bz - e;
        double x1 = bx + sx + e;
        double y1 = by + sy + e;
        double z1 = bz + sz + e;
        t.startDrawing(GL11.GL_LINES);
        quadLines(t, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1);
        quadLines(t, x0, y1, z0, x1, y1, z0, x1, y1, z1, x0, y1, z1);
        t.addVertex(x0, y0, z0);
        t.addVertex(x0, y1, z0);
        t.addVertex(x1, y0, z0);
        t.addVertex(x1, y1, z0);
        t.addVertex(x1, y0, z1);
        t.addVertex(x1, y1, z1);
        t.addVertex(x0, y0, z1);
        t.addVertex(x0, y1, z1);
        t.draw();
    }

    @SubscribeEvent
    public void onRenderGameOverlay(RenderGameOverlayEvent.Post event) {
        if (event.type != RenderGameOverlayEvent.ElementType.TEXT) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.currentScreen != null || mc.thePlayer == null || mc.theWorld == null) {
            return;
        }
        ClientBrushManager manager = ClientBrushManager.getInstance();
        BrushSnapshot.Entry entry = manager.getHeldBrush(mc);
        if (entry == null) {
            return;
        }

        int topY = 4;
        ClientPreviewManager previewManager = ClientPreviewManager.getInstance();
        boolean previewHudShown = (previewManager.getActiveSnapshot() != null && previewManager.getActiveSnapshot()
            .getDimensionId() == mc.theWorld.provider.dimensionId) || previewManager.isLoading();
        if (previewHudShown) {
            topY += 28;
        }
        ClientSelectionManager selManager = ClientSelectionManager.getInstance();
        SelectionSnapshot selSnap = selManager.getServerSnapshot();
        boolean selectionHudShown = selManager.isNativeCuiEnabled() && selSnap != null
            && (selSnap.hasPrimary() || selSnap.isDefined())
            && selSnap.getDimensionId() == mc.theWorld.provider.dimensionId;
        if (selectionHudShown) {
            topY += 28;
        }

        FontRenderer font = mc.fontRenderer;
        boolean hasIcon = entry.hasBlock() && entry.getBlockId() > 0;
        int textLeft = hasIcon ? 27 : 9;

        String targetSuffix;
        if (!manager.isBrushPreviewEnabled()) {
            targetSuffix = " \u00a7c[HIDDEN]";
        } else if (lastTarget != null) {
            targetSuffix = " \u00a77@" + lastTarget.x + "," + lastTarget.y + "," + lastTarget.z;
        } else {
            targetSuffix = " \u00a7e[No block]";
        }

        String line1 = "\u00a76[WE Brush] \u00a7f" + entry.getBrushLabel()
            + " \u00a77("
            + entry.getDimensionSummary()
            + ")"
            + (entry.isHollow() ? " \u00a7b[H]" : "")
            + targetSuffix;

        StringBuilder l2 = new StringBuilder();
        if (!entry.getMaterialLabel()
            .isEmpty()) {
            l2.append("\u00a77Blk: \u00a7f")
                .append(entry.getMaterialLabel())
                .append("  ");
        }
        if (!entry.getMaskLabel()
            .isEmpty()) {
            l2.append("\u00a77Mask: \u00a7d")
                .append(entry.getMaskLabel())
                .append("  ");
        }
        l2.append("\u00a77Rng: \u00a7f")
            .append(entry.getRange())
            .append("  [\u00a7e")
            .append(KeyHandler.getSchematicViewerKeyDisplay())
            .append("\u00a77] Brush");
        String line2 = l2.toString();

        int boxWidth = Math.max(font.getStringWidth(line1), font.getStringWidth(line2)) + textLeft + 4;
        Gui.drawRect(4, topY, 4 + boxWidth, topY + 24, 0x9010141A);

        if (hasIcon) {
            drawBlockIcon(mc, entry.getBlockId(), entry.getBlockMeta(), 8, topY + 4);
        }

        font.drawStringWithShadow(line1, textLeft, topY + 3, 0xFFFFFF);
        font.drawStringWithShadow(line2, textLeft, topY + 13, 0xDDDDDD);
    }

    private void drawBlockIcon(Minecraft mc, int blockId, int meta, int x, int y) {
        try {
            int safeMeta = Math.max(0, meta);
            if (blockId != cachedIconBlockId || safeMeta != cachedIconBlockMeta) {
                cachedIconBlockId = blockId;
                cachedIconBlockMeta = safeMeta;
                Block block = Block.getBlockById(blockId);
                Item item = block != null ? Item.getItemFromBlock(block) : null;
                cachedIconStack = item != null ? new ItemStack(item, 1, safeMeta) : null;
            }
            if (cachedIconStack == null) {
                return;
            }
            GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_LIGHTING_BIT);
            try {
                RenderHelper.enableGUIStandardItemLighting();
                GL11.glEnable(GL11.GL_DEPTH_TEST);
                GL11.glEnable(GL11.GL_BLEND);
                ITEM_RENDERER
                    .renderItemAndEffectIntoGUI(mc.fontRenderer, mc.getTextureManager(), cachedIconStack, x, y);
            } finally {
                RenderHelper.disableStandardItemLighting();
                GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
                GL11.glPopAttrib();
            }
        } catch (Throwable ignored) {}
    }

    private static float[] colorFor(BrushSnapshot.Entry entry) {
        switch (entry.getBrushKind()) {
            case BrushSnapshot.KIND_SMOOTH:
                return COLOR_SMOOTH;
            case BrushSnapshot.KIND_GRAVITY:
                return COLOR_GRAVITY;
            case BrushSnapshot.KIND_EXTINGUISH:
                return COLOR_EXTINGUISH;
            case BrushSnapshot.KIND_BUTCHER:
                return COLOR_BUTCHER;
            case BrushSnapshot.KIND_CLIPBOARD:
                return COLOR_CLIPBOARD;
            default:
                return entry.isHollow() ? COLOR_HOLLOW : COLOR_DEFAULT;
        }
    }

    private void compileLists(BrushSnapshot.Entry entry, VoxelShell shell, float opacity) {
        if (shell.count <= 0) {
            disposeLists();
            return;
        }
        if (!hasLists || displayListBase <= 0 || !GL11.glIsList(displayListBase)) {
            displayListBase = GLAllocation.generateDisplayLists(3);
            if (displayListBase <= 0) {
                hasLists = false;
                return;
            }
            hasLists = true;
        }

        int stride = shell.stride;
        Tessellator tess = Tessellator.instance;

        // List 0: textured ghost block quads (baked vertex alpha)
        cachedHasTextureList = false;
        if (entry.hasBlock() && entry.getBlockId() > 0) {
            try {
                Block block = Block.getBlockById(entry.getBlockId());
                if (block != null) {
                    int meta = Math.max(0, entry.getBlockMeta());
                    IIcon[] icons = new IIcon[6];
                    boolean anyIcon = false;
                    for (int side = 0; side < 6; side++) {
                        try {
                            IIcon icon = block.getIcon(side, meta);
                            icons[side] = icon;
                            if (icon != null) {
                                anyIcon = true;
                            }
                        } catch (Throwable ignored) {
                            icons[side] = null;
                        }
                    }
                    if (anyIcon) {
                        int tint = 0xFFFFFF;
                        try {
                            tint = block.getRenderColor(meta);
                        } catch (Throwable ignored) {}
                        float tr = ((tint >> 16) & 0xFF) / 255.0F;
                        float tg = ((tint >> 8) & 0xFF) / 255.0F;
                        float tb = (tint & 0xFF) / 255.0F;

                        GL11.glNewList(displayListBase, GL11.GL_COMPILE);
                        tess.startDrawing(GL11.GL_QUADS);
                        int batch = 0;
                        for (int i = 0; i < shell.count; i++) {
                            emitTexturedFaces(
                                tess,
                                shell.x[i],
                                shell.y[i],
                                shell.z[i],
                                stride,
                                shell.faceMask[i],
                                icons,
                                tr,
                                tg,
                                tb,
                                opacity);
                            if (++batch >= TESS_BATCH_SIZE) {
                                tess.draw();
                                tess.startDrawing(GL11.GL_QUADS);
                                batch = 0;
                            }
                        }
                        if (batch > 0) {
                            tess.draw();
                        }
                        GL11.glEndList();
                        cachedHasTextureList = true;
                    }
                }
            } catch (Throwable t) {
                logger.log(Level.FINE, "Fallback to tint preview for brush block ID " + entry.getBlockId(), t);
                cachedHasTextureList = false;
            }
        }

        // List 1: untextured voxel quads (fallback / non-block brushes)
        GL11.glNewList(displayListBase + 1, GL11.GL_COMPILE);
        tess.startDrawing(GL11.GL_QUADS);
        int batch = 0;
        for (int i = 0; i < shell.count; i++) {
            emitSolidFaces(tess, shell.x[i], shell.y[i], shell.z[i], stride, shell.faceMask[i]);
            if (++batch >= TESS_BATCH_SIZE) {
                tess.draw();
                tess.startDrawing(GL11.GL_QUADS);
                batch = 0;
            }
        }
        if (batch > 0) {
            tess.draw();
        }
        GL11.glEndList();

        // List 2: crisp block-aligned wireframe edges
        GL11.glNewList(displayListBase + 2, GL11.GL_COMPILE);
        tess.startDrawing(GL11.GL_LINES);
        batch = 0;
        for (int i = 0; i < shell.count; i++) {
            emitVoxelEdges(tess, shell.x[i], shell.y[i], shell.z[i], stride, shell.faceMask[i]);
            if (++batch >= TESS_BATCH_SIZE) {
                tess.draw();
                tess.startDrawing(GL11.GL_LINES);
                batch = 0;
            }
        }
        if (batch > 0) {
            tess.draw();
        }
        GL11.glEndList();
    }

    private void disposeLists() {
        if (hasLists) {
            GLAllocation.deleteDisplayLists(displayListBase);
            displayListBase = -1;
            hasLists = false;
        }
        cachedHasTextureList = false;
        lastCompiledOpacity = -1.0F;
    }

    private static void emitTexturedFaces(Tessellator t, int bx, int by, int bz, int s, byte mask, IIcon[] icons,
        float tr, float tg, float tb, float alpha) {
        double x0 = bx - EPS;
        double y0 = by - EPS;
        double z0 = bz - EPS;
        double x1 = bx + s + EPS;
        double y1 = by + s + EPS;
        double z1 = bz + s + EPS;

        if ((mask & VoxelShellBuilder.FACE_NEG_Y) != 0 && icons[0] != null) {
            IIcon ic = icons[0];
            t.setColorRGBA_F(tr * 0.55F, tg * 0.55F, tb * 0.55F, alpha);
            t.addVertexWithUV(x0, y0, z0, ic.getMinU(), ic.getMinV());
            t.addVertexWithUV(x1, y0, z0, ic.getMaxU(), ic.getMinV());
            t.addVertexWithUV(x1, y0, z1, ic.getMaxU(), ic.getMaxV());
            t.addVertexWithUV(x0, y0, z1, ic.getMinU(), ic.getMaxV());
        }
        if ((mask & VoxelShellBuilder.FACE_POS_Y) != 0 && icons[1] != null) {
            IIcon ic = icons[1];
            t.setColorRGBA_F(tr, tg, tb, alpha);
            t.addVertexWithUV(x0, y1, z1, ic.getMinU(), ic.getMaxV());
            t.addVertexWithUV(x1, y1, z1, ic.getMaxU(), ic.getMaxV());
            t.addVertexWithUV(x1, y1, z0, ic.getMaxU(), ic.getMinV());
            t.addVertexWithUV(x0, y1, z0, ic.getMinU(), ic.getMinV());
        }
        if ((mask & VoxelShellBuilder.FACE_NEG_Z) != 0 && icons[2] != null) {
            IIcon ic = icons[2];
            t.setColorRGBA_F(tr * 0.80F, tg * 0.80F, tb * 0.80F, alpha);
            t.addVertexWithUV(x1, y0, z0, ic.getMinU(), ic.getMaxV());
            t.addVertexWithUV(x0, y0, z0, ic.getMaxU(), ic.getMaxV());
            t.addVertexWithUV(x0, y1, z0, ic.getMaxU(), ic.getMinV());
            t.addVertexWithUV(x1, y1, z0, ic.getMinU(), ic.getMinV());
        }
        if ((mask & VoxelShellBuilder.FACE_POS_Z) != 0 && icons[3] != null) {
            IIcon ic = icons[3];
            t.setColorRGBA_F(tr * 0.80F, tg * 0.80F, tb * 0.80F, alpha);
            t.addVertexWithUV(x0, y0, z1, ic.getMinU(), ic.getMaxV());
            t.addVertexWithUV(x1, y0, z1, ic.getMaxU(), ic.getMaxV());
            t.addVertexWithUV(x1, y1, z1, ic.getMaxU(), ic.getMinV());
            t.addVertexWithUV(x0, y1, z1, ic.getMinU(), ic.getMinV());
        }
        if ((mask & VoxelShellBuilder.FACE_NEG_X) != 0 && icons[4] != null) {
            IIcon ic = icons[4];
            t.setColorRGBA_F(tr * 0.65F, tg * 0.65F, tb * 0.65F, alpha);
            t.addVertexWithUV(x0, y0, z0, ic.getMinU(), ic.getMaxV());
            t.addVertexWithUV(x0, y0, z1, ic.getMaxU(), ic.getMaxV());
            t.addVertexWithUV(x0, y1, z1, ic.getMaxU(), ic.getMinV());
            t.addVertexWithUV(x0, y1, z0, ic.getMinU(), ic.getMinV());
        }
        if ((mask & VoxelShellBuilder.FACE_POS_X) != 0 && icons[5] != null) {
            IIcon ic = icons[5];
            t.setColorRGBA_F(tr * 0.65F, tg * 0.65F, tb * 0.65F, alpha);
            t.addVertexWithUV(x1, y0, z1, ic.getMinU(), ic.getMaxV());
            t.addVertexWithUV(x1, y0, z0, ic.getMaxU(), ic.getMaxV());
            t.addVertexWithUV(x1, y1, z0, ic.getMaxU(), ic.getMinV());
            t.addVertexWithUV(x1, y1, z1, ic.getMinU(), ic.getMinV());
        }
    }

    private static void emitSolidFaces(Tessellator t, int bx, int by, int bz, int s, byte mask) {
        double x0 = bx - EPS;
        double y0 = by - EPS;
        double z0 = bz - EPS;
        double x1 = bx + s + EPS;
        double y1 = by + s + EPS;
        double z1 = bz + s + EPS;

        if ((mask & VoxelShellBuilder.FACE_NEG_Y) != 0) {
            t.addVertex(x0, y0, z0);
            t.addVertex(x1, y0, z0);
            t.addVertex(x1, y0, z1);
            t.addVertex(x0, y0, z1);
        }
        if ((mask & VoxelShellBuilder.FACE_POS_Y) != 0) {
            t.addVertex(x0, y1, z1);
            t.addVertex(x1, y1, z1);
            t.addVertex(x1, y1, z0);
            t.addVertex(x0, y1, z0);
        }
        if ((mask & VoxelShellBuilder.FACE_NEG_Z) != 0) {
            t.addVertex(x1, y0, z0);
            t.addVertex(x0, y0, z0);
            t.addVertex(x0, y1, z0);
            t.addVertex(x1, y1, z0);
        }
        if ((mask & VoxelShellBuilder.FACE_POS_Z) != 0) {
            t.addVertex(x0, y0, z1);
            t.addVertex(x1, y0, z1);
            t.addVertex(x1, y1, z1);
            t.addVertex(x0, y1, z1);
        }
        if ((mask & VoxelShellBuilder.FACE_NEG_X) != 0) {
            t.addVertex(x0, y0, z0);
            t.addVertex(x0, y0, z1);
            t.addVertex(x0, y1, z1);
            t.addVertex(x0, y1, z0);
        }
        if ((mask & VoxelShellBuilder.FACE_POS_X) != 0) {
            t.addVertex(x1, y0, z1);
            t.addVertex(x1, y0, z0);
            t.addVertex(x1, y1, z0);
            t.addVertex(x1, y1, z1);
        }
    }

    private static void emitVoxelEdges(Tessellator t, int bx, int by, int bz, int s, byte mask) {
        double x0 = bx - EPS;
        double y0 = by - EPS;
        double z0 = bz - EPS;
        double x1 = bx + s + EPS;
        double y1 = by + s + EPS;
        double z1 = bz + s + EPS;

        // Deduplicated 12 cube edges: each edge is emitted at most once if either adjacent face is exposed.
        if ((mask & (VoxelShellBuilder.FACE_NEG_X | VoxelShellBuilder.FACE_NEG_Y)) != 0)
            line(t, x0, y0, z0, x0, y0, z1);
        if ((mask & (VoxelShellBuilder.FACE_NEG_X | VoxelShellBuilder.FACE_POS_Y)) != 0)
            line(t, x0, y1, z0, x0, y1, z1);
        if ((mask & (VoxelShellBuilder.FACE_POS_X | VoxelShellBuilder.FACE_NEG_Y)) != 0)
            line(t, x1, y0, z0, x1, y0, z1);
        if ((mask & (VoxelShellBuilder.FACE_POS_X | VoxelShellBuilder.FACE_POS_Y)) != 0)
            line(t, x1, y1, z0, x1, y1, z1);

        if ((mask & (VoxelShellBuilder.FACE_NEG_Y | VoxelShellBuilder.FACE_NEG_Z)) != 0)
            line(t, x0, y0, z0, x1, y0, z0);
        if ((mask & (VoxelShellBuilder.FACE_NEG_Y | VoxelShellBuilder.FACE_POS_Z)) != 0)
            line(t, x0, y0, z1, x1, y0, z1);
        if ((mask & (VoxelShellBuilder.FACE_POS_Y | VoxelShellBuilder.FACE_NEG_Z)) != 0)
            line(t, x0, y1, z0, x1, y1, z0);
        if ((mask & (VoxelShellBuilder.FACE_POS_Y | VoxelShellBuilder.FACE_POS_Z)) != 0)
            line(t, x0, y1, z1, x1, y1, z1);

        if ((mask & (VoxelShellBuilder.FACE_NEG_X | VoxelShellBuilder.FACE_NEG_Z)) != 0)
            line(t, x0, y0, z0, x0, y1, z0);
        if ((mask & (VoxelShellBuilder.FACE_NEG_X | VoxelShellBuilder.FACE_POS_Z)) != 0)
            line(t, x0, y0, z1, x0, y1, z1);
        if ((mask & (VoxelShellBuilder.FACE_POS_X | VoxelShellBuilder.FACE_NEG_Z)) != 0)
            line(t, x1, y0, z0, x1, y1, z0);
        if ((mask & (VoxelShellBuilder.FACE_POS_X | VoxelShellBuilder.FACE_POS_Z)) != 0)
            line(t, x1, y0, z1, x1, y1, z1);
    }

    private static void line(Tessellator t, double x0, double y0, double z0, double x1, double y1, double z1) {
        t.addVertex(x0, y0, z0);
        t.addVertex(x1, y1, z1);
    }

    private static void emitBoxLines(Tessellator t, int bx, int by, int bz, int s) {
        double e = 0.015D;
        double x0 = bx - e;
        double y0 = by - e;
        double z0 = bz - e;
        double x1 = bx + s + e;
        double y1 = by + s + e;
        double z1 = bz + s + e;
        t.startDrawing(GL11.GL_LINES);
        quadLines(t, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1);
        quadLines(t, x0, y1, z0, x1, y1, z0, x1, y1, z1, x0, y1, z1);
        t.addVertex(x0, y0, z0);
        t.addVertex(x0, y1, z0);
        t.addVertex(x1, y0, z0);
        t.addVertex(x1, y1, z0);
        t.addVertex(x1, y0, z1);
        t.addVertex(x1, y1, z1);
        t.addVertex(x0, y0, z1);
        t.addVertex(x0, y1, z1);
        t.draw();
    }

    private static void quadLines(Tessellator t, double ax, double ay, double az, double bx, double by, double bz,
        double cx, double cy, double cz, double dx, double dy, double dz) {
        t.addVertex(ax, ay, az);
        t.addVertex(bx, by, bz);
        t.addVertex(bx, by, bz);
        t.addVertex(cx, cy, cz);
        t.addVertex(cx, cy, cz);
        t.addVertex(dx, dy, dz);
        t.addVertex(dx, dy, dz);
        t.addVertex(ax, ay, az);
    }
}
