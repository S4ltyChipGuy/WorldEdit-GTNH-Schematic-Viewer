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

import java.util.ArrayList;
import java.util.List;

import com.sk89q.worldedit.forge.ForgeWorldEdit;
import com.sk89q.worldedit.forge.preview.BrushSnapshot;

import cpw.mods.fml.common.network.ByteBufUtils;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import io.netty.buffer.ByteBuf;

public class PacketBrushSync implements IMessage {

    private BrushSnapshot snapshot;

    public PacketBrushSync() {}

    public PacketBrushSync(BrushSnapshot snapshot) {
        this.snapshot = snapshot != null ? snapshot : BrushSnapshot.EMPTY;
    }

    public BrushSnapshot getSnapshot() {
        return snapshot != null ? snapshot : BrushSnapshot.EMPTY;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        int rawCount = buf.readShort() & 0xFFFF;
        int count = Math.min(rawCount, BrushSnapshot.MAX_SYNC_ENTRIES);
        List<BrushSnapshot.Entry> list = new ArrayList<BrushSnapshot.Entry>(count);
        for (int i = 0; i < rawCount; i++) {
            int itemId = buf.readInt();
            byte kind = buf.readByte();
            int flags = buf.readByte() & 0xFF;
            boolean hollow = (flags & 1) != 0;
            boolean hasBlock = (flags & 2) != 0;
            double radius = buf.readDouble();
            int height = buf.readInt();
            int range = buf.readInt();
            int blockId = buf.readInt();
            int blockMeta = buf.readInt();
            String brushLabel = ByteBufUtils.readUTF8String(buf);
            String matLabel = ByteBufUtils.readUTF8String(buf);
            String maskLabel = ByteBufUtils.readUTF8String(buf);
            int clipSizeX = buf.readInt();
            int clipSizeY = buf.readInt();
            int clipSizeZ = buf.readInt();
            int clipOffsetX = buf.readInt();
            int clipOffsetY = buf.readInt();
            int clipOffsetZ = buf.readInt();
            if (i < count) {
                list.add(
                    new BrushSnapshot.Entry(
                        itemId,
                        kind,
                        hollow,
                        radius,
                        height,
                        range,
                        hasBlock,
                        blockId,
                        blockMeta,
                        brushLabel,
                        matLabel,
                        maskLabel,
                        clipSizeX,
                        clipSizeY,
                        clipSizeZ,
                        clipOffsetX,
                        clipOffsetY,
                        clipOffsetZ));
            }
        }
        snapshot = list.isEmpty() ? BrushSnapshot.EMPTY : new BrushSnapshot(list);
    }

    @Override
    public void toBytes(ByteBuf buf) {
        List<BrushSnapshot.Entry> entries = getSnapshot().getEntries();
        int count = Math.min(entries.size(), BrushSnapshot.MAX_SYNC_ENTRIES);
        buf.writeShort(count);
        for (int i = 0; i < count; i++) {
            BrushSnapshot.Entry e = entries.get(i);
            buf.writeInt(e.getItemId());
            buf.writeByte(e.getBrushKind());
            int flags = 0;
            if (e.isHollow()) flags |= 1;
            if (e.hasBlock()) flags |= 2;
            buf.writeByte(flags);
            buf.writeDouble(e.getRadius());
            buf.writeInt(e.getHeight());
            buf.writeInt(e.getRange());
            buf.writeInt(e.getBlockId());
            buf.writeInt(e.getBlockMeta());
            ByteBufUtils.writeUTF8String(buf, e.getBrushLabel());
            ByteBufUtils.writeUTF8String(buf, e.getMaterialLabel());
            ByteBufUtils.writeUTF8String(buf, e.getMaskLabel());
            buf.writeInt(e.getClipSizeX());
            buf.writeInt(e.getClipSizeY());
            buf.writeInt(e.getClipSizeZ());
            buf.writeInt(e.getClipOffsetX());
            buf.writeInt(e.getClipOffsetY());
            buf.writeInt(e.getClipOffsetZ());
        }
    }

    public static class Handler implements IMessageHandler<PacketBrushSync, IMessage> {

        @Override
        public IMessage onMessage(PacketBrushSync message, MessageContext ctx) {
            ForgeWorldEdit.proxy.onBrushSyncPacket(message);
            return null;
        }
    }
}
