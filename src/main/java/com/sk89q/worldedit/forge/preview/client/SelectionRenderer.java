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

import java.util.logging.Level;
import java.util.logging.Logger;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.renderer.GLAllocation;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.entity.EntityLivingBase;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.client.event.RenderWorldLastEvent;

import org.lwjgl.opengl.GL11;

import com.sk89q.worldedit.forge.KeyHandler;
import com.sk89q.worldedit.forge.WorldEditConfig;
import com.sk89q.worldedit.forge.preview.SelectionSnapshot;
import com.sk89q.worldedit.forge.preview.VoxelShellBuilder;
import com.sk89q.worldedit.forge.preview.VoxelShellBuilder.VoxelShell;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;

/**
 * Renders the native Minecraft block-aligned voxel 3D selection CUI (no smooth curves) with mixed depth-tested + faint
 * X-Ray visibility, live cursor preview, key-point markers, and compact HUD badge.
 */
public class SelectionRenderer {

    private static final Logger logger = Logger.getLogger(SelectionRenderer.class.getCanonicalName());
    private static final double EPS = 0.004D;

    private SelectionSnapshot lastSnapshot;
    private int lastMaxSurface = -1;
    private VoxelShell cachedShell = VoxelShell.EMPTY;
    private int displayListBase = -1;
    private boolean hasLists = false;

    @SubscribeEvent
    public void onRenderWorldLast(RenderWorldLastEvent event) {
        Minecraft mc = Minecraft.getMinecraft();
        ClientSelectionManager manager = ClientSelectionManager.getInstance();

        if (!manager.isNativeCuiEnabled() || mc.theWorld == null || mc.renderViewEntity == null) {
            disposeLists();
            lastSnapshot = null;
            cachedShell = VoxelShell.EMPTY;
            return;
        }

        ClientPreviewManager previewManager = ClientPreviewManager.getInstance();
        if (previewManager.hasActivePreview() && previewManager.isVisible() && !manager.isHoldingWand(mc.thePlayer)) {
            return;
        }

        SelectionSnapshot snap = manager.getEffectiveSnapshot(mc, event.partialTicks);
        if (snap == null || (!snap.hasPrimary() && !snap.isDefined())) {
            disposeLists();
            lastSnapshot = null;
            cachedShell = VoxelShell.EMPTY;
            return;
        }

        int maxSurface = WorldEditConfig.Cui.maxVoxelSurfaceBlocks;
        if (hasLists && (displayListBase <= 0 || !GL11.glIsList(displayListBase))) {
            hasLists = false;
            displayListBase = -1;
            lastSnapshot = null;
        }
        if ((snap != lastSnapshot && !snap.equals(lastSnapshot)) || maxSurface != lastMaxSurface) {
            lastSnapshot = snap;
            lastMaxSurface = maxSurface;
            try {
                cachedShell = snap.isDefined() ? VoxelShellBuilder.build(snap, maxSurface) : VoxelShell.EMPTY;
                compileLists(cachedShell);
            } catch (Throwable t) {
                logger.log(Level.WARNING, "Failed to rebuild selection voxel CUI", t);
                disposeLists();
                cachedShell = VoxelShell.EMPTY;
            }
        }

        EntityLivingBase view = mc.renderViewEntity;
        double camX = view.lastTickPosX + (view.posX - view.lastTickPosX) * event.partialTicks;
        double camY = view.lastTickPosY + (view.posY - view.lastTickPosY) * event.partialTicks;
        double camZ = view.lastTickPosZ + (view.posZ - view.lastTickPosZ) * event.partialTicks;

        boolean live = manager.isShowingLiveCursor(mc);
        boolean hollow = manager.getFillMode() == ClientSelectionManager.FillMode.HOLLOW;
        ClientSelectionManager.VisualStyle style = manager.getVisualStyle();

        // Color palette (R, G, B)
        float r, g, b;
        if (live) {
            r = 0.25F;
            g = 0.90F;
            b = 1.00F;
        } else if (hollow) {
            r = 0.65F;
            g = 0.45F;
            b = 1.00F;
        } else {
            r = 0.20F;
            g = 0.92F;
            b = 0.60F;
        }

        GL11.glPushMatrix();
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT | GL11.GL_LINE_BIT);
        try {
            GL11.glTranslated(-camX, -camY, -camZ);
            GL11.glDisable(GL11.GL_TEXTURE_2D);
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glDisable(GL11.GL_CULL_FACE);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            GL11.glDepthMask(false);

            if (hasLists && cachedShell.count > 0) {
                // 1) Translucent voxel face tint (depth-tested against world blocks)
                if (style == ClientSelectionManager.VisualStyle.TINT
                    || style == ClientSelectionManager.VisualStyle.BOTH) {
                    GL11.glEnable(GL11.GL_DEPTH_TEST);
                    GL11.glDepthFunc(GL11.GL_LEQUAL);
                    float tintAlpha = hollow ? 0.22F : (live ? 0.14F : 0.16F);
                    GL11.glColor4f(r, g, b, tintAlpha);
                    GL11.glCallList(displayListBase);
                }

                // 2) Block-grid wireframe edges: crisp depth-tested + faint X-Ray behind walls
                if (style == ClientSelectionManager.VisualStyle.GRID
                    || style == ClientSelectionManager.VisualStyle.BOTH) {
                    GL11.glEnable(GL11.GL_DEPTH_TEST);
                    GL11.glDepthFunc(GL11.GL_LEQUAL);
                    GL11.glLineWidth(2.0F);
                    GL11.glColor4f(r, g, b, live ? 0.85F : 0.88F);
                    GL11.glCallList(displayListBase + 1);

                    GL11.glDisable(GL11.GL_DEPTH_TEST);
                    GL11.glLineWidth(1.0F);
                    GL11.glColor4f(r, g, b, 0.25F);
                    GL11.glCallList(displayListBase + 1);
                }
            }

            // 3) Key-point markers (Center / Pos1 / Pos2 / Vertices / Live cursor)
            renderMarkers(snap, manager, live);
        } finally {
            GL11.glLineWidth(1.0F);
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            GL11.glDepthMask(true);
            GL11.glDepthFunc(GL11.GL_LEQUAL);
            GL11.glEnable(GL11.GL_DEPTH_TEST);
            GL11.glEnable(GL11.GL_CULL_FACE);
            GL11.glEnable(GL11.GL_TEXTURE_2D);
            OpenGlHelper.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO);
            GL11.glDisable(GL11.GL_BLEND);
            OpenGlHelper.setActiveTexture(OpenGlHelper.defaultTexUnit);
            GL11.glPopAttrib();
            GL11.glPopMatrix();
        }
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
        ClientSelectionManager manager = ClientSelectionManager.getInstance();
        if (!manager.isNativeCuiEnabled()) {
            return;
        }
        SelectionSnapshot snap = manager.getServerSnapshot();
        if (snap == null || (!snap.hasPrimary() && !snap.isDefined())
            || snap.getDimensionId() != mc.theWorld.provider.dimensionId) {
            return;
        }

        SelectionSnapshot effective = lastSnapshot != null ? lastSnapshot : snap;
        boolean live = manager.isShowingLiveCursor(mc);
        ClientPreviewManager previewManager = ClientPreviewManager.getInstance();
        boolean previewHudShown = (previewManager.getActiveSnapshot() != null && previewManager.getActiveSnapshot()
            .getDimensionId() == mc.theWorld.provider.dimensionId) || previewManager.isLoading();

        int topY = previewHudShown ? 32 : 4;
        FontRenderer font = mc.fontRenderer;

        String modeLabel = effective.getModeName() + (live ? " \u00a7e[LIVE]" : "");
        String line1 = "\u00a7d[WE Sel] \u00a7f" + modeLabel + " \u00a77(" + effective.getDimensionSummary() + ")";
        String fillText = formatCount(effective.getArea());
        String shellText = effective.isDefined() ? formatCount(cachedShell.estimatedShellBlocks) : "0";
        String modeTag = manager.getFillMode() == ClientSelectionManager.FillMode.HOLLOW ? " \u00a7b[Hollow]" : "";
        String line2 = "\u00a77Blks: \u00a7f" + fillText
            + " \u00a77(Shell: \u00a7b"
            + shellText
            + "\u00a77)"
            + modeTag
            + "  [\u00a7e"
            + KeyHandler.getSchematicViewerKeyDisplay()
            + "\u00a77] Shapes";

        int boxWidth = Math.max(font.getStringWidth(line1), font.getStringWidth(line2)) + 10;
        Gui.drawRect(4, topY, 4 + boxWidth, topY + 24, 0x9010141A);
        font.drawStringWithShadow(line1, 9, topY + 3, 0xFFFFFF);
        font.drawStringWithShadow(line2, 9, topY + 13, 0xDDDDDD);
    }

    private void compileLists(VoxelShell shell) {
        if (shell.count <= 0) {
            disposeLists();
            return;
        }
        if (!hasLists) {
            displayListBase = GLAllocation.generateDisplayLists(2);
            hasLists = true;
        }

        int stride = shell.stride;
        Tessellator tess = Tessellator.instance;
        final int batchSize = 8192;

        // List 0: translucent voxel quads (color applied dynamically at draw time)
        GL11.glNewList(displayListBase, GL11.GL_COMPILE);
        tess.startDrawing(GL11.GL_QUADS);
        int batch = 0;
        for (int i = 0; i < shell.count; i++) {
            emitVoxelFaces(tess, shell.x[i], shell.y[i], shell.z[i], stride, shell.faceMask[i]);
            if (++batch >= batchSize) {
                tess.draw();
                tess.startDrawing(GL11.GL_QUADS);
                batch = 0;
            }
        }
        if (batch > 0) {
            tess.draw();
        }
        GL11.glEndList();

        // List 1: crisp block-aligned wireframe edges (color applied dynamically at draw time)
        GL11.glNewList(displayListBase + 1, GL11.GL_COMPILE);
        tess.startDrawing(GL11.GL_LINES);
        batch = 0;
        for (int i = 0; i < shell.count; i++) {
            emitVoxelEdges(tess, shell.x[i], shell.y[i], shell.z[i], stride, shell.faceMask[i]);
            if (++batch >= batchSize) {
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
        if (hasLists && displayListBase >= 0) {
            GLAllocation.deleteDisplayLists(displayListBase);
            displayListBase = -1;
            hasLists = false;
        }
    }

    private static void emitVoxelFaces(Tessellator tess, int bx, int by, int bz, int s, byte mask) {
        double x0 = bx - EPS;
        double y0 = by - EPS;
        double z0 = bz - EPS;
        double x1 = bx + s + EPS;
        double y1 = by + s + EPS;
        double z1 = bz + s + EPS;

        if ((mask & VoxelShellBuilder.FACE_NEG_X) != 0) {
            tess.addVertex(x0, y0, z0);
            tess.addVertex(x0, y0, z1);
            tess.addVertex(x0, y1, z1);
            tess.addVertex(x0, y1, z0);
        }
        if ((mask & VoxelShellBuilder.FACE_POS_X) != 0) {
            tess.addVertex(x1, y0, z1);
            tess.addVertex(x1, y0, z0);
            tess.addVertex(x1, y1, z0);
            tess.addVertex(x1, y1, z1);
        }
        if ((mask & VoxelShellBuilder.FACE_NEG_Y) != 0) {
            tess.addVertex(x0, y0, z1);
            tess.addVertex(x0, y0, z0);
            tess.addVertex(x1, y0, z0);
            tess.addVertex(x1, y0, z1);
        }
        if ((mask & VoxelShellBuilder.FACE_POS_Y) != 0) {
            tess.addVertex(x0, y1, z0);
            tess.addVertex(x0, y1, z1);
            tess.addVertex(x1, y1, z1);
            tess.addVertex(x1, y1, z0);
        }
        if ((mask & VoxelShellBuilder.FACE_NEG_Z) != 0) {
            tess.addVertex(x1, y0, z0);
            tess.addVertex(x0, y0, z0);
            tess.addVertex(x0, y1, z0);
            tess.addVertex(x1, y1, z0);
        }
        if ((mask & VoxelShellBuilder.FACE_POS_Z) != 0) {
            tess.addVertex(x0, y0, z1);
            tess.addVertex(x1, y0, z1);
            tess.addVertex(x1, y1, z1);
            tess.addVertex(x0, y1, z1);
        }
    }

    private static void emitVoxelEdges(Tessellator tess, int bx, int by, int bz, int s, byte mask) {
        double x0 = bx - EPS;
        double y0 = by - EPS;
        double z0 = bz - EPS;
        double x1 = bx + s + EPS;
        double y1 = by + s + EPS;
        double z1 = bz + s + EPS;

        // Deduplicated 12 cube edges: each edge is emitted at most once if either adjacent face is exposed.
        if ((mask & (VoxelShellBuilder.FACE_NEG_X | VoxelShellBuilder.FACE_NEG_Y)) != 0)
            line(tess, x0, y0, z0, x0, y0, z1);
        if ((mask & (VoxelShellBuilder.FACE_NEG_X | VoxelShellBuilder.FACE_POS_Y)) != 0)
            line(tess, x0, y1, z0, x0, y1, z1);
        if ((mask & (VoxelShellBuilder.FACE_POS_X | VoxelShellBuilder.FACE_NEG_Y)) != 0)
            line(tess, x1, y0, z0, x1, y0, z1);
        if ((mask & (VoxelShellBuilder.FACE_POS_X | VoxelShellBuilder.FACE_POS_Y)) != 0)
            line(tess, x1, y1, z0, x1, y1, z1);

        if ((mask & (VoxelShellBuilder.FACE_NEG_Y | VoxelShellBuilder.FACE_NEG_Z)) != 0)
            line(tess, x0, y0, z0, x1, y0, z0);
        if ((mask & (VoxelShellBuilder.FACE_NEG_Y | VoxelShellBuilder.FACE_POS_Z)) != 0)
            line(tess, x0, y0, z1, x1, y0, z1);
        if ((mask & (VoxelShellBuilder.FACE_POS_Y | VoxelShellBuilder.FACE_NEG_Z)) != 0)
            line(tess, x0, y1, z0, x1, y1, z0);
        if ((mask & (VoxelShellBuilder.FACE_POS_Y | VoxelShellBuilder.FACE_POS_Z)) != 0)
            line(tess, x0, y1, z1, x1, y1, z1);

        if ((mask & (VoxelShellBuilder.FACE_NEG_X | VoxelShellBuilder.FACE_NEG_Z)) != 0)
            line(tess, x0, y0, z0, x0, y1, z0);
        if ((mask & (VoxelShellBuilder.FACE_NEG_X | VoxelShellBuilder.FACE_POS_Z)) != 0)
            line(tess, x0, y0, z1, x0, y1, z1);
        if ((mask & (VoxelShellBuilder.FACE_POS_X | VoxelShellBuilder.FACE_NEG_Z)) != 0)
            line(tess, x1, y0, z0, x1, y1, z0);
        if ((mask & (VoxelShellBuilder.FACE_POS_X | VoxelShellBuilder.FACE_POS_Z)) != 0)
            line(tess, x1, y0, z1, x1, y1, z1);
    }

    private static void renderMarkers(SelectionSnapshot snap, ClientSelectionManager manager, boolean live) {
        byte mode = snap.getMode();
        boolean centerMode = mode == SelectionSnapshot.MODE_SPHERE || mode == SelectionSnapshot.MODE_ELLIPSOID
            || mode == SelectionSnapshot.MODE_CYLINDER;

        if (snap.hasPrimary()) {
            if (centerMode) {
                int cy = mode == SelectionSnapshot.MODE_CYLINDER ? snap.getMinY() : snap.getPrimaryY();
                drawMarkerBlock(snap.getPrimaryX(), cy, snap.getPrimaryZ(), 1.00F, 0.82F, 0.15F);
            } else {
                drawMarkerBlock(snap.getPrimaryX(), snap.getPrimaryY(), snap.getPrimaryZ(), 0.20F, 1.00F, 0.35F);
            }
        }

        if (!centerMode && snap.hasSecondary()
            && (mode == SelectionSnapshot.MODE_CUBOID || mode == SelectionSnapshot.MODE_EXTEND)) {
            drawMarkerBlock(snap.getSecondaryX(), snap.getSecondaryY(), snap.getSecondaryZ(), 0.25F, 0.65F, 1.00F);
        }

        if (mode == SelectionSnapshot.MODE_POLY || mode == SelectionSnapshot.MODE_CONVEX) {
            int count = snap.getPointCount();
            for (int i = 0; i < count; i++) {
                float cr = i == 0 ? 0.20F : 0.85F;
                float cg = i == 0 ? 1.00F : 0.45F;
                float cb = i == 0 ? 0.35F : 1.00F;
                drawMarkerBlock(snap.getPointX(i), snap.getPointY(i), snap.getPointZ(i), cr, cg, cb);
            }
        }

        if (live && manager.hasCursorTarget()) {
            drawMarkerBlock(
                manager.getLastCursorX(),
                manager.getLastCursorY(),
                manager.getLastCursorZ(),
                1.00F,
                0.95F,
                0.25F);
        }
    }

    private static void drawMarkerBlock(int x, int y, int z, float r, float g, float b) {
        double x0 = x - 0.015D;
        double y0 = y - 0.015D;
        double z0 = z - 0.015D;
        double x1 = x + 1.015D;
        double y1 = y + 1.015D;
        double z1 = z + 1.015D;

        GL11.glEnable(GL11.GL_DEPTH_TEST);
        GL11.glDepthFunc(GL11.GL_LEQUAL);
        GL11.glLineWidth(2.6F);
        drawBox(x0, y0, z0, x1, y1, z1, r, g, b, 0.95F);

        GL11.glDisable(GL11.GL_DEPTH_TEST);
        GL11.glLineWidth(1.2F);
        drawBox(x0, y0, z0, x1, y1, z1, r, g, b, 0.38F);
    }

    private static void drawBox(double x0, double y0, double z0, double x1, double y1, double z1, float r, float g,
        float b, float a) {
        Tessellator tess = Tessellator.instance;
        tess.startDrawing(GL11.GL_LINES);
        tess.setColorRGBA_F(r, g, b, a);
        line(tess, x0, y0, z0, x1, y0, z0);
        line(tess, x1, y0, z0, x1, y0, z1);
        line(tess, x1, y0, z1, x0, y0, z1);
        line(tess, x0, y0, z1, x0, y0, z0);
        line(tess, x0, y1, z0, x1, y1, z0);
        line(tess, x1, y1, z0, x1, y1, z1);
        line(tess, x1, y1, z1, x0, y1, z1);
        line(tess, x0, y1, z1, x0, y1, z0);
        line(tess, x0, y0, z0, x0, y1, z0);
        line(tess, x1, y0, z0, x1, y1, z0);
        line(tess, x1, y0, z1, x1, y1, z1);
        line(tess, x0, y0, z1, x0, y1, z1);
        tess.draw();
    }

    private static void line(Tessellator tess, double x0, double y0, double z0, double x1, double y1, double z1) {
        tess.addVertex(x0, y0, z0);
        tess.addVertex(x1, y1, z1);
    }

    private static String formatCount(int count) {
        if (count >= 1000000) {
            return String.format("%.1fM", count / 1000000.0D);
        }
        if (count >= 1000) {
            return String.format("%.1fk", count / 1000.0D);
        }
        return String.valueOf(count);
    }
}
