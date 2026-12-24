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

package com.sk89q.worldedit.forge.preview.net;

import com.sk89q.worldedit.forge.preview.ForgePreviewSyncHandler;

import cpw.mods.fml.common.network.ByteBufUtils;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import io.netty.buffer.ByteBuf;

public class PacketBrushAction implements IMessage {

    public static final byte ACTION_REQUEST_SYNC = 0;
    public static final byte ACTION_CONFIGURE = 1;
    public static final byte ACTION_UNBIND = 2;
    public static final byte ACTION_UNDO = 3;

    public static final byte FLAG_CLIP_IGNORE_AIR = 1 << 0;
    public static final byte FLAG_CLIP_USE_ORIGIN = 1 << 1;

    private byte action;
    private byte brushKind;
    private boolean hollow;
    private byte flags;
    private double radius;
    private int height;
    private int range;
    private String pattern;
    private String mask;

    public PacketBrushAction() {}

    public PacketBrushAction(byte action, byte brushKind, boolean hollow, double radius, int height, int range,
        String pattern, String mask) {
        this(action, brushKind, hollow, (byte) 0, radius, height, range, pattern, mask);
    }

    public PacketBrushAction(byte action, byte brushKind, boolean hollow, byte flags, double radius, int height,
        int range, String pattern, String mask) {
        this.action = action;
        this.brushKind = brushKind;
        this.hollow = hollow;
        this.flags = flags;
        this.radius = radius;
        this.height = height;
        this.range = range;
        this.pattern = pattern != null ? pattern : "";
        this.mask = mask != null ? mask : "";
    }

    public byte getAction() {
        return action;
    }

    public byte getBrushKind() {
        return brushKind;
    }

    public boolean isHollow() {
        return hollow;
    }

    public byte getFlags() {
        return flags;
    }

    public double getRadius() {
        return radius;
    }

    public int getHeight() {
        return height;
    }

    public int getRange() {
        return range;
    }

    public String getPattern() {
        return pattern != null ? pattern : "";
    }

    public String getMask() {
        return mask != null ? mask : "";
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        action = buf.readByte();
        brushKind = buf.readByte();
        hollow = buf.readBoolean();
        flags = buf.readByte();
        radius = buf.readDouble();
        height = buf.readInt();
        range = buf.readInt();
        pattern = ByteBufUtils.readUTF8String(buf);
        mask = ByteBufUtils.readUTF8String(buf);
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeByte(action);
        buf.writeByte(brushKind);
        buf.writeBoolean(hollow);
        buf.writeByte(flags);
        buf.writeDouble(radius);
        buf.writeInt(height);
        buf.writeInt(range);
        ByteBufUtils.writeUTF8String(buf, getPattern());
        ByteBufUtils.writeUTF8String(buf, getMask());
    }

    public static class Handler implements IMessageHandler<PacketBrushAction, IMessage> {

        @Override
        public IMessage onMessage(PacketBrushAction message, MessageContext ctx) {
            ForgePreviewSyncHandler.handleBrushAction(ctx.getServerHandler().playerEntity, message);
            return null;
        }
    }
}
