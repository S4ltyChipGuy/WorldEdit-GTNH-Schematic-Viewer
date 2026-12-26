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

/**
 * Client-to-server actions for the Clipboard History tab, saving raw copies to {@code .schematic}, and renaming
 * existing {@code .schematic} files.
 */
public class PacketClipboardHistoryAction implements IMessage {

    public static final byte ACTION_REQUEST_SYNC = 0;
    public static final byte ACTION_REQUEST_THUMB = 1;
    public static final byte ACTION_PREVIEW_IN_WORLD = 2;
    public static final byte ACTION_USE_AS_BRUSH = 3;
    public static final byte ACTION_RENAME_ENTRY = 4;
    public static final byte ACTION_TOGGLE_PIN = 5;
    public static final byte ACTION_DELETE_ENTRY = 6;
    public static final byte ACTION_SAVE_SCHEMATIC = 7;
    public static final byte ACTION_RENAME_SCHEMATIC = 8;
    public static final byte ACTION_CLEAR_UNPINNED = 9;

    public static final byte FLAG_OVERWRITE = 1 << 0;

    private byte action;
    private int entryId;
    private byte flags;
    private String text = "";
    private String text2 = "";

    public PacketClipboardHistoryAction() {}

    public PacketClipboardHistoryAction(byte action, int entryId, byte flags, String text, String text2) {
        this.action = action;
        this.entryId = entryId;
        this.flags = flags;
        this.text = text != null ? text : "";
        this.text2 = text2 != null ? text2 : "";
    }

    public byte getAction() {
        return action;
    }

    public int getEntryId() {
        return entryId;
    }

    public byte getFlags() {
        return flags;
    }

    public String getText() {
        return text != null ? text : "";
    }

    public String getText2() {
        return text2 != null ? text2 : "";
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        action = buf.readByte();
        entryId = buf.readInt();
        flags = buf.readByte();
        text = ByteBufUtils.readUTF8String(buf);
        text2 = ByteBufUtils.readUTF8String(buf);
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeByte(action);
        buf.writeInt(entryId);
        buf.writeByte(flags);
        ByteBufUtils.writeUTF8String(buf, getText());
        ByteBufUtils.writeUTF8String(buf, getText2());
    }

    public static class Handler implements IMessageHandler<PacketClipboardHistoryAction, IMessage> {

        @Override
        public IMessage onMessage(PacketClipboardHistoryAction message, MessageContext ctx) {
            ForgePreviewSyncHandler.handleClipboardHistoryAction(ctx.getServerHandler().playerEntity, message);
            return null;
        }
    }
}
