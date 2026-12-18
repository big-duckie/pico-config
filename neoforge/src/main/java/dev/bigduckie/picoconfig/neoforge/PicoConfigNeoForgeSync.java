/*
 * SPDX-FileCopyrightText: 2026 Big Duckie
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */

package dev.bigduckie.picoconfig.neoforge;

import dev.bigduckie.picoconfig.PicoConfigLifecycle;
import dev.bigduckie.picoconfig.PicoConfigSync;
import dev.bigduckie.picoconfig.network.SyncPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartingEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

/**
 * Registers NeoForge networking and game event hooks for config syncing.
 *
 * <p>Tracks the running server so config saves can broadcast updates to connected players.
 */
public final class PicoConfigNeoForgeSync {
    private static volatile MinecraftServer currentServer;

    private PicoConfigNeoForgeSync() {
    }

    /**
     * Registers the optional play-to-client payload and sets the sync transport.
     */
    public static void registerPayloads(IEventBus modEventBus) {
        modEventBus.addListener(RegisterPayloadHandlersEvent.class, event -> event.registrar("1")
                .optional()
                .playToClient(SyncPayload.TYPE, SyncPayload.STREAM_CODEC,
                        (payload, context) -> PicoConfigSync.receive(payload)));
        PicoConfigSync.registerTransport(PicoConfigNeoForgeSync::broadcast);
    }

    /**
     * Registers player login sync, server starting, and server stopped handlers.
     */
    public static void registerGameEvents() {
        NeoForge.EVENT_BUS.addListener(PlayerEvent.PlayerLoggedInEvent.class, event -> {
            if (!(event.getEntity() instanceof ServerPlayer player) || !canSync(player)) {
                return;
            }
            for (SyncPayload payload : PicoConfigSync.createJoinPayloads()) {
                PacketDistributor.sendToPlayer(player, payload);
            }
        });

        NeoForge.EVENT_BUS.addListener(ServerStartingEvent.class, event -> {
            currentServer = event.getServer();
            PicoConfigLifecycle.serverStarting();
        });
        NeoForge.EVENT_BUS.addListener(ServerStoppedEvent.class, event -> {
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
                    PacketDistributor.sendToPlayer(player, payload);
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
     * Returns whether the player is a remote client connected with the sync channel.
     */
    private static boolean canSync(ServerPlayer player) {
        return !PicoConfigSync.isLocalIntegratedPlayer(player)
                && NetworkRegistry.hasChannel(player.connection, SyncPayload.ID);
    }
}
