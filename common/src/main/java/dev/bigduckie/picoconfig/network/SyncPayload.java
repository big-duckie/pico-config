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
import org.jetbrains.annotations.NotNull;

/**
 * Versioned envelope for server-to-client config sync packets.
 *
 * @param protocolVersion sync protocol version sent by the server
 * @param data encoded mod id, config name, type id, revision, and TOML values
 */
public record SyncPayload(int protocolVersion, byte[] data) implements CustomPacketPayload {
    /** Maximum allowed size of {@link #data()} in bytes. */
    public static final int MAX_DATA_SIZE = 512 * 1024;
    /** Resource location used to register the payload on both sides. */
    public static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath(PicoConfigMod.MOD_ID, "sync");
    /** Payload type derived from {@link #ID}. */
    public static final Type<SyncPayload> TYPE = new Type<>(ID);
    /**
     * Stream codec for the payload. Rejects data larger than {@link #MAX_DATA_SIZE} on read.
     */
    public static final StreamCodec<FriendlyByteBuf, SyncPayload> STREAM_CODEC = StreamCodec.of(
            (buffer, payload) -> {
                buffer.writeVarInt(payload.protocolVersion());
                buffer.writeByteArray(payload.data());
            },
            buffer -> new SyncPayload(buffer.readVarInt(), buffer.readByteArray(MAX_DATA_SIZE))
    );

    /**
     * Returns the registered payload type.
     */
    @Override
    public @NotNull Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
