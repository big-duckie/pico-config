/*
 * SPDX-FileCopyrightText: 2026 Big Duckie
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */

package dev.bigduckie.picoconfig.fabric.client;

import dev.bigduckie.picoconfig.PicoConfigSync;
import dev.bigduckie.picoconfig.network.SyncPayload;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

/**
 * Fabric client entrypoint for Pico Config.
 *
 * <p>Receives config sync payloads and restores local values after disconnecting.
 */
public final class PicoConfigFabricClient implements ClientModInitializer {
    /**
     * Registers the sync payload receiver and disconnect handler on the client thread.
     */
    @SuppressWarnings("resource")
    @Override
    public void onInitializeClient() {
        ClientPlayNetworking.registerGlobalReceiver(SyncPayload.TYPE, (payload, context) ->
                context.client().execute(() -> PicoConfigSync.receive(payload)));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> PicoConfigSync.restoreAll());
    }
}
