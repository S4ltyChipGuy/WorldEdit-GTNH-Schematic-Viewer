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

import java.util.Set;

import net.minecraft.block.Block;
import net.minecraft.block.material.MapColor;
import net.minecraft.client.renderer.GLAllocation;
import net.minecraft.client.renderer.RenderBlocks;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.init.Blocks;
import net.minecraft.util.IIcon;
import net.minecraftforge.client.ForgeHooksClient;

import org.lwjgl.opengl.GL11;

import com.sk89q.worldedit.forge.preview.PreviewSnapshot;

/**
 * One 16x16x16 compiled OpenGL display-list chunk of a schematic preview.
 */
public final class PreviewRenderSection {

    private final int originX;
    private final int originY;
    private final int originZ;
    private final int sizeX;
    private final int sizeY;
    private final int sizeZ;
    private final boolean[] skipPass = new boolean[] { true, true };

    private int displayListBase = -1;
    private boolean dirty = true;

    public PreviewRenderSection(int originX, int originY, int originZ, int sizeX, int sizeY, int sizeZ) {
        this.originX = originX;
        this.originY = originY;
        this.originZ = originZ;
        this.sizeX = sizeX;
        this.sizeY = sizeY;
        this.sizeZ = sizeZ;
    }

    public int getOriginX() {
        return originX;
    }

    public int getOriginY() {
        return originY;
    }

    public int getOriginZ() {
        return originZ;
    }

    public int getSizeX() {
        return sizeX;
    }

    public int getSizeY() {
        return sizeY;
    }

    public int getSizeZ() {
        return sizeZ;
    }

    public double distanceSqTo(double localCamX, double localCamY, double localCamZ) {
        double dx = (originX + sizeX * 0.5D) - localCamX;
        double dy = (originY + sizeY * 0.5D) - localCamY;
        double dz = (originZ + sizeZ * 0.5D) - localCamZ;
        return dx * dx + dy * dy + dz * dz;
    }

    public boolean intersectsLayer(ClientPreviewManager.LayerMode mode, int layerY) {
        if (mode == ClientPreviewManager.LayerMode.SINGLE) {
            return layerY >= originY && layerY < originY + sizeY;
        }
        if (mode == ClientPreviewManager.LayerMode.BELOW_AND_CURRENT) {
            return originY <= layerY;
        }
        return true;
    }

    public boolean isDirty() {
        return dirty;
    }

    public void markDirty() {
        dirty = true;
    }

    /**
     * Marks this section dirty if its OpenGL display list was invalidated externally (e.g. F3+A, Angelica reload,
     * or resource pack refresh).
     */
    public void invalidateListIfMissing() {
        if (!dirty && (!skipPass[0] || !skipPass[1]) && (displayListBase <= 0 || !GL11.glIsList(displayListBase))) {
            displayListBase = -1;
            skipPass[0] = true;
            skipPass[1] = true;
            dirty = true;
        }
    }

    private static void resetRenderBlocksState(RenderBlocks rb) {
        rb.clearOverrideBlockTexture();
        rb.renderAllFaces = false;
        rb.flipTexture = false;
        rb.uvRotateTop = 0;
        rb.uvRotateBottom = 0;
        rb.uvRotateEast = 0;
        rb.uvRotateWest = 0;
        rb.uvRotateNorth = 0;
        rb.uvRotateSouth = 0;
    }

    public void compile(PreviewBlockAccess access, RenderBlocks renderBlocks, Set<Integer> brokenRenderBlockIds) {
        dirty = false;
        skipPass[0] = true;
        skipPass[1] = true;

        PreviewSnapshot snapshot = access.getSnapshot();
        int endX = originX + sizeX;
        int endY = originY + sizeY;
        int endZ = originZ + sizeZ;

        ForgeHooksClient.setWorldRendererRB(renderBlocks);
        try {
            for (int pass = 0; pass < 2; pass++) {
                boolean hasMorePasses = false;
                boolean listOpen = false;
                boolean drewAny = false;
                int lastCustomBlockId = -1;
                Tessellator tess = Tessellator.instance;

                try {
                    for (int y = originY; y < endY; y++) {
                        if (!access.isYLayerVisible(y)) {
                            continue;
                        }
                        for (int z = originZ; z < endZ; z++) {
                            for (int x = originX; x < endX; x++) {
                                int pIdx = snapshot.getPaletteIndex(x, y, z);
                                if (pIdx == 0) {
                                    continue;
                                }
                                Block block = access.getPaletteBlock(pIdx);
                                if (block == Blocks.air) {
                                    continue;
                                }
                                if (access.getPaletteRenderBlockPass(pIdx) > pass) {
                                    hasMorePasses = true;
                                }
                                if (!access.canRenderPaletteInPass(pIdx, pass)) {
                                    continue;
                                }
                                if (access.isPaletteOpaque(pIdx) && access.isFullyOccluded(x, y, z)) {
                                    continue;
                                }

                                if (!listOpen) {
                                    if (displayListBase <= 0 || !GL11.glIsList(displayListBase)) {
                                        displayListBase = GLAllocation.generateDisplayLists(2);
                                        if (displayListBase <= 0) {
                                            dirty = true;
                                            return;
                                        }
                                    }
                                    listOpen = true;
                                    GL11.glNewList(displayListBase + pass, GL11.GL_COMPILE);
                                    tess.startDrawingQuads();
                                    tess.setTranslation(0.0D, 0.0D, 0.0D);
                                }

                                int blockId = snapshot.getPaletteBlockId(pIdx);
                                int renderType = access.getPaletteRenderType(pIdx);
                                if (renderType == -1 || brokenRenderBlockIds.contains(blockId)) {
                                    if (pass == 0 || !access.canRenderPaletteInPass(pIdx, 0)) {
                                        drawFallbackCube(tess, block, snapshot.getPaletteBlockData(pIdx), x, y, z);
                                        drewAny = true;
                                    }
                                    continue;
                                }

                                if (renderType != 0) {
                                    lastCustomBlockId = blockId;
                                }

                                try {
                                    boolean rendered = renderBlocks.renderBlockByRenderType(block, x, y, z);
                                    resetRenderBlocksState(renderBlocks);
                                    tess.setTranslation(0.0D, 0.0D, 0.0D);
                                    if (rendered) {
                                        drewAny = true;
                                    } else if (renderType != 0 && (pass == 0 || !access.canRenderPaletteInPass(pIdx, 0))
                                        && !access.isFullyOccluded(x, y, z)) {
                                            drawFallbackCube(tess, block, snapshot.getPaletteBlockData(pIdx), x, y, z);
                                            drewAny = true;
                                        }
                                } catch (Throwable t) {
                                    resetRenderBlocksState(renderBlocks);
                                    brokenRenderBlockIds.add(blockId);
                                    try {
                                        tess.draw();
                                    } catch (IllegalStateException ignored) {}
                                    tess.setTranslation(0.0D, 0.0D, 0.0D);
                                    GL11.glEndList();
                                    listOpen = false;
                                    skipPass[pass] = true;
                                    dirty = true;
                                    return;
                                }
                            }
                        }
                    }

                    if (listOpen) {
                        int bytes;
                        try {
                            bytes = tess.draw();
                        } catch (IllegalStateException e) {
                            // A custom ISBRH prematurely ended the Tessellator; blacklist it and recompile next frame.
                            if (lastCustomBlockId >= 0) {
                                brokenRenderBlockIds.add(lastCustomBlockId);
                            }
                            tess.setTranslation(0.0D, 0.0D, 0.0D);
                            GL11.glEndList();
                            listOpen = false;
                            skipPass[pass] = true;
                            dirty = true;
                            return;
                        }
                        tess.setTranslation(0.0D, 0.0D, 0.0D);
                        GL11.glEndList();
                        listOpen = false;
                        skipPass[pass] = !drewAny && bytes <= 0;
                    }
                } finally {
                    if (listOpen) {
                        try {
                            tess.draw();
                        } catch (IllegalStateException ignored) {}
                        tess.setTranslation(0.0D, 0.0D, 0.0D);
                        GL11.glEndList();
                    }
                }

                if (!hasMorePasses) {
                    break;
                }
            }
        } finally {
            resetRenderBlocksState(renderBlocks);
            ForgeHooksClient.setWorldRendererRB(null);
        }
    }

    public void renderPass(int pass) {
        if (displayListBase > 0 && !skipPass[pass]) {
            GL11.glCallList(displayListBase + pass);
        }
    }

    public void dispose() {
        if (displayListBase >= 0) {
            GLAllocation.deleteDisplayLists(displayListBase);
            displayListBase = -1;
        }
        skipPass[0] = true;
        skipPass[1] = true;
    }

    private static void drawFallbackCube(Tessellator tess, Block block, int meta, int x, int y, int z) {
        IIcon[] icons = new IIcon[6];
        IIcon firstIcon = null;
        for (int side = 0; side < 6; side++) {
            try {
                IIcon icon = block.getIcon(side, meta);
                icons[side] = icon;
                if (icon != null && firstIcon == null) {
                    firstIcon = icon;
                }
            } catch (Throwable ignored) {
                icons[side] = null;
            }
        }

        boolean usingRealIcons = firstIcon != null;
        int rgb = 0xFFFFFF;
        if (usingRealIcons) {
            try {
                rgb = block.getRenderColor(meta);
            } catch (Throwable ignored) {
                rgb = 0xFFFFFF;
            }
        } else {
            rgb = 0x99AACC;
            try {
                MapColor mapColor = block.getMapColor(meta);
                if (mapColor != null && mapColor.colorValue != 0) {
                    rgb = mapColor.colorValue;
                }
            } catch (Throwable ignored) {}
            firstIcon = Blocks.wool.getIcon(0, 0);
        }

        float r = ((rgb >> 16) & 0xFF) / 255.0F;
        float g = ((rgb >> 8) & 0xFF) / 255.0F;
        float b = (rgb & 0xFF) / 255.0F;

        double pad = usingRealIcons ? 0.0D : 0.04D;
        double x0 = x + pad;
        double x1 = x + 1.0D - pad;
        double y0 = y + pad;
        double y1 = y + 1.0D - pad;
        double z0 = z + pad;
        double z1 = z + 1.0D - pad;

        tess.setBrightness((14 << 20) | (14 << 4));

        // Top (+Y, side 1)
        IIcon top = icons[1] != null ? icons[1] : firstIcon;
        tess.setColorOpaque_F(r, g, b);
        tess.addVertexWithUV(x0, y1, z1, top != null ? top.getMinU() : 0.0D, top != null ? top.getMaxV() : 1.0D);
        tess.addVertexWithUV(x1, y1, z1, top != null ? top.getMaxU() : 1.0D, top != null ? top.getMaxV() : 1.0D);
        tess.addVertexWithUV(x1, y1, z0, top != null ? top.getMaxU() : 1.0D, top != null ? top.getMinV() : 0.0D);
        tess.addVertexWithUV(x0, y1, z0, top != null ? top.getMinU() : 0.0D, top != null ? top.getMinV() : 0.0D);

        // Bottom (-Y, side 0)
        IIcon bot = icons[0] != null ? icons[0] : firstIcon;
        tess.setColorOpaque_F(r * 0.5F, g * 0.5F, b * 0.5F);
        tess.addVertexWithUV(x0, y0, z0, bot != null ? bot.getMinU() : 0.0D, bot != null ? bot.getMinV() : 0.0D);
        tess.addVertexWithUV(x1, y0, z0, bot != null ? bot.getMaxU() : 1.0D, bot != null ? bot.getMinV() : 0.0D);
        tess.addVertexWithUV(x1, y0, z1, bot != null ? bot.getMaxU() : 1.0D, bot != null ? bot.getMaxV() : 1.0D);
        tess.addVertexWithUV(x0, y0, z1, bot != null ? bot.getMinU() : 0.0D, bot != null ? bot.getMaxV() : 1.0D);

        // North (-Z, side 2)
        IIcon north = icons[2] != null ? icons[2] : firstIcon;
        tess.setColorOpaque_F(r * 0.8F, g * 0.8F, b * 0.8F);
        tess.addVertexWithUV(
            x0,
            y0,
            z0,
            north != null ? north.getMaxU() : 1.0D,
            north != null ? north.getMaxV() : 1.0D);
        tess.addVertexWithUV(
            x0,
            y1,
            z0,
            north != null ? north.getMaxU() : 1.0D,
            north != null ? north.getMinV() : 0.0D);
        tess.addVertexWithUV(
            x1,
            y1,
            z0,
            north != null ? north.getMinU() : 0.0D,
            north != null ? north.getMinV() : 0.0D);
        tess.addVertexWithUV(
            x1,
            y0,
            z0,
            north != null ? north.getMinU() : 0.0D,
            north != null ? north.getMaxV() : 1.0D);

        // South (+Z, side 3)
        IIcon south = icons[3] != null ? icons[3] : firstIcon;
        tess.setColorOpaque_F(r * 0.8F, g * 0.8F, b * 0.8F);
        tess.addVertexWithUV(
            x0,
            y0,
            z1,
            south != null ? south.getMinU() : 0.0D,
            south != null ? south.getMaxV() : 1.0D);
        tess.addVertexWithUV(
            x1,
            y0,
            z1,
            south != null ? south.getMaxU() : 1.0D,
            south != null ? south.getMaxV() : 1.0D);
        tess.addVertexWithUV(
            x1,
            y1,
            z1,
            south != null ? south.getMaxU() : 1.0D,
            south != null ? south.getMinV() : 0.0D);
        tess.addVertexWithUV(
            x0,
            y1,
            z1,
            south != null ? south.getMinU() : 0.0D,
            south != null ? south.getMinV() : 0.0D);

        // West (-X, side 4)
        IIcon west = icons[4] != null ? icons[4] : firstIcon;
        tess.setColorOpaque_F(r * 0.6F, g * 0.6F, b * 0.6F);
        tess.addVertexWithUV(x0, y0, z0, west != null ? west.getMinU() : 0.0D, west != null ? west.getMaxV() : 1.0D);
        tess.addVertexWithUV(x0, y0, z1, west != null ? west.getMaxU() : 1.0D, west != null ? west.getMaxV() : 1.0D);
        tess.addVertexWithUV(x0, y1, z1, west != null ? west.getMaxU() : 1.0D, west != null ? west.getMinV() : 0.0D);
        tess.addVertexWithUV(x0, y1, z0, west != null ? west.getMinU() : 0.0D, west != null ? west.getMinV() : 0.0D);

        // East (+X, side 5)
        IIcon east = icons[5] != null ? icons[5] : firstIcon;
        tess.setColorOpaque_F(r * 0.6F, g * 0.6F, b * 0.6F);
        tess.addVertexWithUV(x1, y0, z1, east != null ? east.getMinU() : 0.0D, east != null ? east.getMaxV() : 1.0D);
        tess.addVertexWithUV(x1, y0, z0, east != null ? east.getMaxU() : 1.0D, east != null ? east.getMaxV() : 1.0D);
        tess.addVertexWithUV(x1, y1, z0, east != null ? east.getMaxU() : 1.0D, east != null ? east.getMinV() : 0.0D);
        tess.addVertexWithUV(x1, y1, z1, east != null ? east.getMinU() : 0.0D, east != null ? east.getMinV() : 0.0D);
    }
}
