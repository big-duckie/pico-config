/*
 * SPDX-FileCopyrightText: 2026 Big Duckie
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */

package dev.bigduckie.picoconfig.fabric;

import dev.bigduckie.picoconfig.PicoConfigLifecycle;
import dev.bigduckie.picoconfig.PicoConfigSync;
import dev.bigduckie.picoconfig.network.SyncPayload;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/**
 * Registers Fabric networking and lifecycle hooks for config syncing.
 *
 * <p>Tracks the running server so config saves can broadcast updates to connected players.
 */
public final class PicoConfigFabricSync {
    private static volatile MinecraftServer currentServer;

    private PicoConfigFabricSync() {
    }

    /**
     * Registers the S2C payload type, the sync transport, join sync, and server lifecycle hooks.
     */
    public static void initCommon() {
        PayloadTypeRegistry.playS2C().register(SyncPayload.TYPE, SyncPayload.STREAM_CODEC);
        PicoConfigSync.registerTransport(PicoConfigFabricSync::broadcast);

        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            ServerPlayer player = handler.player;
            if (!canSync(player)) {
                return;
            }
            for (SyncPayload payload : PicoConfigSync.createJoinPayloads()) {
                ServerPlayNetworking.send(player, payload);
            }
        });

        ServerLifecycleEvents.SERVER_STARTING.register(server -> {
            currentServer = server;
            PicoConfigLifecycle.serverStarting();
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            PicoConfigLifecycle.serverStopped();
            currentServer = null;
        });
    }

    /**
     * Sends a payload to every connected player that can receive config syncs.
     *
     * <p>Runs on the server thread when called from elsewhere.
     */
    private static void broadcast(SyncPayload payload) {
        MinecraftServer server = currentServer;
        if (server == null) {
            return;
        }

        Runnable task = () -> {
            if (currentServer != server) {
                return;
            }
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                if (canSync(player)) {
                    ServerPlayNetworking.send(player, payload);
                }
            }
        };

        if (server.isSameThread()) {
            task.run();
        } else {
            server.execute(task);
        }
    }

    /**
     * Returns whether the player is a remote client that accepts config sync payloads.
     */
    private static boolean canSync(ServerPlayer player) {
        return !PicoConfigSync.isLocalIntegratedPlayer(player)
                && ServerPlayNetworking.canSend(player, SyncPayload.TYPE);
    }
}
