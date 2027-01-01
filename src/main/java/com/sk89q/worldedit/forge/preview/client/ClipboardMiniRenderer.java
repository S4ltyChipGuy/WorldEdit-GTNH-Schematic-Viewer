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

import javax.annotation.Nullable;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.RenderBlocks;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.texture.TextureMap;

import org.lwjgl.opengl.GL11;

import com.sk89q.worldedit.forge.preview.PreviewSnapshot;

/**
 * Renders an interactive, scissored 3D miniature viewport of a {@link PreviewSnapshot} directly inside a GUI screen
 * using the real Minecraft block atlas and {@link PreviewRenderSection} display lists.
 */
public class ClipboardMiniRenderer {

    private static final Logger logger = Logger.getLogger(ClipboardMiniRenderer.class.getCanonicalName());
    private static final long COMPILE_BUDGET_NANOS = 8L * 1000L * 1000L;

    private final List<PreviewRenderSection> sections = new ArrayList<PreviewRenderSection>();
    private final Set<Integer> brokenRenderBlockIds = new HashSet<Integer>();

    private PreviewSnapshot currentSnapshot;
    private PreviewBlockAccess blockAccess;
    private RenderBlocks renderBlocks;

    public void render(Minecraft mc, @Nullable PreviewSnapshot snapshot, int guiX, int guiY, int guiW, int guiH,
        float yaw, float pitch, float zoom) {
        if (mc == null || snapshot == null || !snapshot.isBlocksIncluded() || guiW <= 4 || guiH <= 4) {
            return;
        }
        if (snapshot != currentSnapshot) {
            rebuildSections(snapshot);
            currentSnapshot = snapshot;
        }

        if (blockAccess != null && renderBlocks != null) {
            long deadline = System.nanoTime() + COMPILE_BUDGET_NANOS;
            for (PreviewRenderSection section : sections) {
                section.invalidateListIfMissing();
                if (section.isDirty()) {
                    try {
                        section.compile(blockAccess, renderBlocks, brokenRenderBlockIds);
                    } catch (Throwable t) {
                        logger.log(Level.FINE, "Failed compiling clipboard mini-viewport section", t);
                    }
                    if (System.nanoTime() >= deadline) {
                        break;
                    }
                }
            }
        }

        int sx = snapshot.getSizeX();
        int sy = snapshot.getSizeY();
        int sz = snapshot.getSizeZ();
        float clampedZoom = Math.max(0.45F, Math.min(4.0F, zoom));
        double radius = Math.sqrt((double) sx * sx + (double) sy * sy + (double) sz * sz) * 0.5D;
        double halfFovTan = Math.tan(Math.toRadians(35.0D) * 0.5D);
        double aspect = (double) guiW / (double) Math.max(1, guiH);
        double fitFactor = Math.min(1.0D, aspect);
        double camDist = ((Math.max(0.5D, radius) / (halfFovTan * fitFactor)) * 1.18D) / clampedZoom;

        ScaledResolution sr = new ScaledResolution(mc, mc.displayWidth, mc.displayHeight);
        int scale = sr.getScaleFactor();
        int fbX = guiX * scale;
        int fbW = Math.max(1, guiW * scale);
        int fbH = Math.max(1, guiH * scale);
        int fbY = mc.displayHeight - (guiY + guiH) * scale;

        GL11.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
        GL11.glMatrixMode(GL11.GL_PROJECTION);
        GL11.glPushMatrix();
        GL11.glMatrixMode(GL11.GL_MODELVIEW);
        GL11.glPushMatrix();
        try {
            GL11.glViewport(fbX, fbY, fbW, fbH);
            GL11.glEnable(GL11.GL_SCISSOR_TEST);
            GL11.glScissor(fbX, fbY, fbW, fbH);
            GL11.glClear(GL11.GL_DEPTH_BUFFER_BIT);

            GL11.glMatrixMode(GL11.GL_PROJECTION);
            GL11.glLoadIdentity();
            double zNear = Math.max(0.1D, camDist * 0.02D);
            double zFar = Math.max(500.0D, camDist + radius * 4.0D + 16.0D);
            double top = zNear * halfFovTan;
            double right = top * aspect;
            GL11.glFrustum(-right, right, -top, top, zNear, zFar);

            GL11.glMatrixMode(GL11.GL_MODELVIEW);
            GL11.glLoadIdentity();
            GL11.glTranslated(0.0D, 0.0D, -camDist);
            GL11.glRotatef(pitch, 1.0F, 0.0F, 0.0F);
            GL11.glRotatef(yaw, 0.0F, 1.0F, 0.0F);
            GL11.glTranslated(-sx * 0.5D, -sy * 0.5D, -sz * 0.5D);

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
            GL11.glDisable(GL11.GL_CULL_FACE);
            GL11.glEnable(GL11.GL_DEPTH_TEST);
            GL11.glDepthFunc(GL11.GL_LEQUAL);
            GL11.glDepthMask(true);
            GL11.glEnable(GL11.GL_ALPHA_TEST);
            GL11.glAlphaFunc(GL11.GL_GREATER, 0.1F);
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);

            // Real block textures
            GL11.glDisable(GL11.GL_BLEND);
            for (PreviewRenderSection section : sections) {
                section.renderPass(0);
            }
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            for (PreviewRenderSection section : sections) {
                section.renderPass(1);
            }

            // Subtle cyan outer wireframe box
            GL11.glDisable(GL11.GL_TEXTURE_2D);
            GL11.glLineWidth(1.0F);
            GL11.glColor4f(0.28F, 0.88F, 1.0F, 0.50F);
            drawBounds(Tessellator.instance, sx, sy, sz);
        } finally {
            // Clear depth inside the scissored viewport so GUI overlays (Spin button, hint label) never get clipped.
            GL11.glClear(GL11.GL_DEPTH_BUFFER_BIT);
            GL11.glDisable(GL11.GL_SCISSOR_TEST);
            GL11.glEnable(GL11.GL_TEXTURE_2D);
            OpenGlHelper.setActiveTexture(OpenGlHelper.defaultTexUnit);
            GL11.glMatrixMode(GL11.GL_MODELVIEW);
            GL11.glPopMatrix();
            GL11.glMatrixMode(GL11.GL_PROJECTION);
            GL11.glPopMatrix();
            GL11.glMatrixMode(GL11.GL_MODELVIEW);
            GL11.glPopAttrib();
        }
    }

    private void rebuildSections(PreviewSnapshot snapshot) {
        dispose();
        int sx = snapshot.getSizeX();
        int sy = snapshot.getSizeY();
        int sz = snapshot.getSizeZ();
        int secX = (sx + 15) >> 4;
        int secY = (sy + 15) >> 4;
        int secZ = (sz + 15) >> 4;
        boolean[] nonEmpty = new boolean[secX * secY * secZ];
        if (snapshot.isSparse()) {
            int idx = 0;
            for (int syi = 0; syi < secY; syi++) {
                for (int szi = 0; szi < secZ; szi++) {
                    for (int sxi = 0; sxi < secX; sxi++) {
                        nonEmpty[idx++] = snapshot.hasNonEmptySection(sxi, syi, szi);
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
        blockAccess = new PreviewBlockAccess(snapshot, ClientPreviewManager.LayerMode.ALL, 0);
        renderBlocks = new RenderBlocks(blockAccess);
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
                        sections.add(new PreviewRenderSection(x, y, z, w, h, d));
                    }
                }
            }
        }
    }

    public void dispose() {
        for (PreviewRenderSection s : sections) {
            s.dispose();
        }
        sections.clear();
        currentSnapshot = null;
        blockAccess = null;
        renderBlocks = null;
    }

    private static void drawBounds(Tessellator t, int sx, int sy, int sz) {
        double e = 0.02D;
        double x0 = -e, y0 = -e, z0 = -e;
        double x1 = sx + e, y1 = sy + e, z1 = sz + e;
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
