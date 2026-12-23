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

import java.nio.charset.StandardCharsets;

import net.minecraft.entity.player.EntityPlayerMP;

import com.sk89q.worldedit.forge.preview.ForgePreviewSyncHandler;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import io.netty.buffer.ByteBuf;

public class PacketSelectionAction implements IMessage {

    public static final byte ACTION_SET_MODE = 0;
    public static final byte ACTION_FILL = 1;
    public static final byte ACTION_HOLLOW = 2;
    public static final byte ACTION_CLEAR = 3;
    public static final byte ACTION_UNDO = 4;
    public static final byte ACTION_DESELECT = 5;
    public static final byte ACTION_REQUEST_SYNC = 6;

    private static final int MAX_PATTERN_BYTES = 256;

    private byte action;
    private byte mode;
    private boolean flag;
    private String pattern = "";

    public PacketSelectionAction() {}

    public PacketSelectionAction(byte action, byte mode, boolean flag, String pattern) {
        this.action = action;
        this.mode = mode;
        this.flag = flag;
        this.pattern = pattern != null ? pattern : "";
    }

    public byte getAction() {
        return action;
    }

    public byte getMode() {
        return mode;
    }

    public boolean isFlag() {
        return flag;
    }

    public String getPattern() {
        return pattern;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        action = buf.readByte();
        mode = buf.readByte();
        flag = buf.readBoolean();
        int len = buf.readShort() & 0xFFFF;
        int readLen = Math.min(len, MAX_PATTERN_BYTES);
        byte[] bytes = new byte[readLen];
        buf.readBytes(bytes);
        if (len > readLen) {
            buf.skipBytes(len - readLen);
        }
        pattern = new String(bytes, StandardCharsets.UTF_8);
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeByte(action);
        buf.writeByte(mode);
        buf.writeBoolean(flag);
        byte[] bytes = (pattern != null ? pattern : "").getBytes(StandardCharsets.UTF_8);
        int len = Math.min(bytes.length, MAX_PATTERN_BYTES);
        buf.writeShort(len);
        buf.writeBytes(bytes, 0, len);
    }

    public static class Handler implements IMessageHandler<PacketSelectionAction, IMessage> {

        @Override
        public IMessage onMessage(PacketSelectionAction message, MessageContext ctx) {
            EntityPlayerMP player = ctx.getServerHandler().playerEntity;
            if (player != null) {
                ForgePreviewSyncHandler.handleSelectionAction(player, message);
            }
            return null;
        }
    }
}
