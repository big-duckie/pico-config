/*
 * SPDX-FileCopyrightText: 2026 Big Duckie
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */

package dev.bigduckie.picoconfig;

import com.electronwill.nightconfig.core.CommentedConfig;
import com.electronwill.nightconfig.toml.TomlFormat;
import dev.bigduckie.picoconfig.api.Config;
import dev.bigduckie.picoconfig.internal.ConfigMapper;
import dev.bigduckie.picoconfig.network.SyncPayload;
import dev.bigduckie.picoconfig.spi.ConfigSyncTransport;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public final class PicoConfigSync {
    /** Sync protocol version sent with payloads and checked on receive. */
    public static final int PROTOCOL_VERSION = 2;
    private static final Logger LOGGER = LogManager.getLogger(PicoConfigSync.class);
    private static volatile ConfigSyncTransport transport;

    private PicoConfigSync() {
    }

    /**
     * Sets the transport used to broadcast config updates from the server.
     *
     * @throws NullPointerException if {@code transport} is null
     */
    public static void registerTransport(ConfigSyncTransport transport) {
        PicoConfigSync.transport = Objects.requireNonNull(transport, "transport");
    }

    /**
     * Creates sync payloads for every active server config with syncable fields.
     *
     * <p>Configs that fail to encode are logged and skipped.
     */
    public static List<SyncPayload> createJoinPayloads() {
        synchronized (PicoConfig.LOCK) {
            List<SyncPayload> payloads = new ArrayList<>();
            for (Config config : PicoConfig.getActiveServerSyncConfigs()) {
                try {
                    SyncPayload payload = createPayload(config);
                    if (payload != null) {
                        payloads.add(payload);
                    }
                } catch (Exception e) {
                    LOGGER.error("Failed to create sync payload for config '{}'", config.getName(), e);
                }
            }
            return payloads;
        }
    }

    /**
     * Handles a received sync payload on the client.
     *
     * <p>Payloads with an unsupported protocol version, malformed data, or unknown configs
     * are logged and ignored.
     */
    public static void receive(SyncPayload payload) {
        if (payload.protocolVersion() != PROTOCOL_VERSION) {
            LOGGER.debug("Ignoring config sync payload with unsupported protocol version {}", payload.protocolVersion());
            return;
        }

        DecodedPayload decoded;
        try {
            decoded = decodePayload(payload.data());
        } catch (Exception e) {
            LOGGER.warn("Ignoring malformed config sync payload", e);
            return;
        }

        CommentedConfig source;
        try {
            source = TomlFormat.instance().createParser().parse(decoded.toml());
        } catch (Exception e) {
            LOGGER.warn("Ignoring malformed config sync data for '{}'", decoded.name(), e);
            return;
        }

        try {
            PicoConfig.applySyncedConfig(decoded.modid(), decoded.name(), decoded.typeId(),
                    decoded.revision(), source);
        } catch (Exception e) {
            LOGGER.warn("Failed to apply synced config '{}'", decoded.name(), e);
        }
    }

    /**
     * Restores local config values after leaving a server.
     */
    public static void restoreAll() {
        PicoConfig.restoreSyncedConfigs();
    }

    /**
     * Returns whether the player owns the integrated singleplayer server.
     */
    @SuppressWarnings("BooleanMethodIsAlwaysInverted")
    public static boolean isLocalIntegratedPlayer(ServerPlayer player) {
        MinecraftServer server = player.getServer();
        return server != null && server.isSingleplayerOwner(player.getGameProfile());
    }

    /**
     * Builds a sync payload for one config, or returns {@code null} when the config has no
     * syncable fields or the payload exceeds {@link SyncPayload#MAX_DATA_SIZE}.
     */
    static SyncPayload createPayload(Config config) {
        if (!ConfigMapper.hasSyncableFields(config)) {
            return null;
        }

        String toml = ConfigMapper.writeToString(config, ConfigMapper.syncFilter(config));
        PicoConfig.SyncMetadata identity = PicoConfig.syncMetadata(config);
        String modid = identity.modid();
        String name = identity.name();
        String typeId = identity.type().id();
        long revision = PicoConfig.nextSyncRevision(config);

        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            try (DataOutputStream out = new DataOutputStream(bytes)) {
                out.writeUTF(modid);
                out.writeUTF(name);
                out.writeUTF(typeId);
                out.writeLong(revision);
                byte[] tomlBytes = toml.getBytes(StandardCharsets.UTF_8);
                out.writeInt(tomlBytes.length);
                out.write(tomlBytes);
            }

            byte[] data = bytes.toByteArray();
            if (data.length > SyncPayload.MAX_DATA_SIZE) {
                LOGGER.warn("Not syncing config '{}' because its sync payload is too large ({} bytes)",
                        name, data.length);
                return null;
            }
            return new SyncPayload(PROTOCOL_VERSION, data);
        } catch (IOException e) {
            LOGGER.error("Failed to encode sync payload for config '{}'", name, e);
            return null;
        }
    }

    /**
     * Sends a payload through the registered transport. Does nothing without a transport.
     */
    static void broadcastPayload(SyncPayload payload) {
        ConfigSyncTransport currentTransport = transport;
        if (currentTransport == null) {
            return;
        }
        try {
            currentTransport.broadcast(payload);
        } catch (Exception e) {
            LOGGER.error("Failed to broadcast synced config", e);
        }
    }

    private static DecodedPayload decodePayload(byte[] data) throws IOException {
        if (data == null || data.length > SyncPayload.MAX_DATA_SIZE) {
            throw new IOException("Invalid sync payload size");
        }

        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(data))) {
            String modid = in.readUTF();
            String name = in.readUTF();
            String typeId = in.readUTF();
            long revision = in.readLong();
            int tomlLength = in.readInt();
            if (tomlLength < 0 || tomlLength > SyncPayload.MAX_DATA_SIZE) {
                throw new IOException("Invalid synced TOML length: " + tomlLength);
            }
            byte[] tomlBytes = in.readNBytes(tomlLength);
            if (tomlBytes.length != tomlLength) {
                throw new IOException("Truncated synced TOML data");
            }
            String toml = new String(tomlBytes, StandardCharsets.UTF_8);
            return new DecodedPayload(modid, name, typeId, revision, toml);
        }
    }

    private record DecodedPayload(String modid, String name, String typeId, long revision, String toml) {
    }
}
