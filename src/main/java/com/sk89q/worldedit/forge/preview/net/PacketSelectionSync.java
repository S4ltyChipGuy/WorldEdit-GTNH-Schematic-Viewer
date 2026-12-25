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

import com.sk89q.worldedit.forge.ForgeWorldEdit;
import com.sk89q.worldedit.forge.preview.SelectionSnapshot;

import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import io.netty.buffer.ByteBuf;

public class PacketSelectionSync implements IMessage {

    private SelectionSnapshot snapshot;

    public PacketSelectionSync() {}

    public PacketSelectionSync(SelectionSnapshot snapshot) {
        this.snapshot = snapshot;
    }

    public SelectionSnapshot getSnapshot() {
        return snapshot;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        int dimensionId = buf.readInt();
        byte mode = buf.readByte();
        int flags = buf.readByte() & 0xFF;
        boolean hasPrimary = (flags & 1) != 0;
        boolean defined = (flags & 2) != 0;
        boolean hasSecondary = (flags & 4) != 0;

        int primaryX = buf.readInt();
        int primaryY = buf.readInt();
        int primaryZ = buf.readInt();
        int secondaryX = buf.readInt();
        int secondaryY = buf.readInt();
        int secondaryZ = buf.readInt();
        double radiusX = buf.readDouble();
        double radiusY = buf.readDouble();
        double radiusZ = buf.readDouble();
        int minY = buf.readInt();
        int maxY = buf.readInt();
        int area = buf.readInt();

        int rawCount = buf.readShort() & 0xFFFF;
        int count = Math.min(rawCount, SelectionSnapshot.MAX_SYNC_POINTS);
        int[] px = new int[count];
        int[] py = new int[count];
        int[] pz = new int[count];
        for (int i = 0; i < rawCount; i++) {
            int x = buf.readInt();
            int y = buf.readInt();
            int z = buf.readInt();
            if (i < count) {
                px[i] = x;
                py[i] = y;
                pz[i] = z;
            }
        }

        snapshot = new SelectionSnapshot(
            dimensionId,
            mode,
            hasPrimary,
            defined,
            primaryX,
            primaryY,
            primaryZ,
            hasSecondary,
            secondaryX,
            secondaryY,
            secondaryZ,
            radiusX,
            radiusY,
            radiusZ,
            minY,
            maxY,
            px,
            py,
            pz,
            area);
    }

    @Override
    public void toBytes(ByteBuf buf) {
        SelectionSnapshot s = snapshot != null ? snapshot : SelectionSnapshot.empty(0, SelectionSnapshot.MODE_CUBOID);
        buf.writeInt(s.getDimensionId());
        buf.writeByte(s.getMode());
        int flags = 0;
        if (s.hasPrimary()) flags |= 1;
        if (s.isDefined()) flags |= 2;
        if (s.hasSecondary()) flags |= 4;
        buf.writeByte(flags);

        buf.writeInt(s.getPrimaryX());
        buf.writeInt(s.getPrimaryY());
        buf.writeInt(s.getPrimaryZ());
        buf.writeInt(s.getSecondaryX());
        buf.writeInt(s.getSecondaryY());
        buf.writeInt(s.getSecondaryZ());
        buf.writeDouble(s.getRadiusX());
        buf.writeDouble(s.getRadiusY());
        buf.writeDouble(s.getRadiusZ());
        buf.writeInt(s.getMinY());
        buf.writeInt(s.getMaxY());
        buf.writeInt(s.getArea());

        int count = Math.min(s.getPointCount(), SelectionSnapshot.MAX_SYNC_POINTS);
        buf.writeShort(count);
        for (int i = 0; i < count; i++) {
            buf.writeInt(s.getPointX(i));
            buf.writeInt(s.getPointY(i));
            buf.writeInt(s.getPointZ(i));
        }
    }

    public static class Handler implements IMessageHandler<PacketSelectionSync, IMessage> {

        @Override
        public IMessage onMessage(PacketSelectionSync message, MessageContext ctx) {
            ForgeWorldEdit.proxy.onSelectionSyncPacket(message);
            return null;
        }
    }
}
