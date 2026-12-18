/*
 * SPDX-FileCopyrightText: 2026 Big Duckie
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */

package dev.bigduckie.picoconfig.network;

import dev.bigduckie.picoconfig.PicoConfigMod;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Versioned envelope for server-to-client config sync packets.
 */
public record SyncPayload(int protocolVersion, byte[] data) implements CustomPacketPayload {
    public static final int MAX_DATA_SIZE = 512 * 1024;
    public static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath(PicoConfigMod.MOD_ID, "sync");
    public static final Type<SyncPayload> TYPE = new Type<>(ID);
    public static final StreamCodec<FriendlyByteBuf, SyncPayload> STREAM_CODEC = StreamCodec.of(
            (buffer, payload) -> {
                buffer.writeVarInt(payload.protocolVersion());
                buffer.writeByteArray(payload.data());
            },
            buffer -> new SyncPayload(buffer.readVarInt(), buffer.readByteArray(MAX_DATA_SIZE))
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
