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
import java.util.Collections;
import java.util.List;

import com.sk89q.worldedit.forge.ForgeWorldEdit;

import cpw.mods.fml.common.network.ByteBufUtils;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import io.netty.buffer.ByteBuf;

/**
 * Server-to-client metadata sync of a player's session-only wand-copy clipboard history.
 */
public class PacketClipboardHistorySync implements IMessage {

    public static final class EntryMeta {

        public final int id;
        public final String name;
        public final int sizeX;
        public final int sizeY;
        public final int sizeZ;
        public final int nonAirCount;
        public final long createdAtMs;
        public final boolean fromCut;
        public final boolean pinned;

        public EntryMeta(int id, String name, int sizeX, int sizeY, int sizeZ, int nonAirCount, long createdAtMs,
            boolean fromCut, boolean pinned) {
            this.id = id;
            this.name = name != null ? name : "";
            this.sizeX = sizeX;
            this.sizeY = sizeY;
            this.sizeZ = sizeZ;
            this.nonAirCount = nonAirCount;
            this.createdAtMs = createdAtMs;
            this.fromCut = fromCut;
            this.pinned = pinned;
        }

        public String getDimensionSummary() {
            return sizeX + "x" + sizeY + "x" + sizeZ;
        }
    }

    private static final int MAX_ENTRIES = 128;

    private int activeId = -1;
    private boolean canSaveSchematics = true;
    private List<EntryMeta> entries = Collections.emptyList();

    public PacketClipboardHistorySync() {}

    public PacketClipboardHistorySync(int activeId, boolean canSaveSchematics, List<EntryMeta> entries) {
        this.activeId = activeId;
        this.canSaveSchematics = canSaveSchematics;
        this.entries = entries != null ? new ArrayList<EntryMeta>(entries) : Collections.<EntryMeta>emptyList();
    }

    public int getActiveId() {
        return activeId;
    }

    public boolean canSaveSchematics() {
        return canSaveSchematics;
    }

    public List<EntryMeta> getEntries() {
        return entries;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        activeId = buf.readInt();
        canSaveSchematics = buf.readBoolean();
        int count = Math.max(0, Math.min(MAX_ENTRIES, buf.readInt()));
        List<EntryMeta> list = new ArrayList<EntryMeta>(count);
        for (int i = 0; i < count; i++) {
            int id = buf.readInt();
            String name = ByteBufUtils.readUTF8String(buf);
            int sx = buf.readInt();
            int sy = buf.readInt();
            int sz = buf.readInt();
            int nonAir = buf.readInt();
            long created = buf.readLong();
            byte flags = buf.readByte();
            list.add(new EntryMeta(id, name, sx, sy, sz, nonAir, created, (flags & 1) != 0, (flags & 2) != 0));
        }
        entries = list;
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(activeId);
        buf.writeBoolean(canSaveSchematics);
        int count = Math.min(MAX_ENTRIES, entries.size());
        buf.writeInt(count);
        for (int i = 0; i < count; i++) {
            EntryMeta e = entries.get(i);
            buf.writeInt(e.id);
            ByteBufUtils.writeUTF8String(buf, e.name);
            buf.writeInt(e.sizeX);
            buf.writeInt(e.sizeY);
            buf.writeInt(e.sizeZ);
            buf.writeInt(e.nonAirCount);
            buf.writeLong(e.createdAtMs);
            byte flags = 0;
            if (e.fromCut) flags |= 1;
            if (e.pinned) flags |= 2;
            buf.writeByte(flags);
        }
    }

    public static class Handler implements IMessageHandler<PacketClipboardHistorySync, IMessage> {

        @Override
        public IMessage onMessage(PacketClipboardHistorySync message, MessageContext ctx) {
            ForgeWorldEdit.proxy.onClipboardHistorySyncPacket(message);
            return null;
        }
    }
}
