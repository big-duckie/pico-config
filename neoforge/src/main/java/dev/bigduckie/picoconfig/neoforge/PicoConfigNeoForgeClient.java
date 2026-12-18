/*
 * SPDX-FileCopyrightText: 2026 Big Duckie
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */

package dev.bigduckie.picoconfig.neoforge;

import dev.bigduckie.picoconfig.PicoConfigSync;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * NeoForge client hooks for Pico Config.
 */
public final class PicoConfigNeoForgeClient {
    private PicoConfigNeoForgeClient() {
    }

    /**
     * Registers a logout listener that restores local config values after syncing.
     */
    public static void register() {
        NeoForge.EVENT_BUS.addListener(ClientPlayerNetworkEvent.LoggingOut.class, event -> PicoConfigSync.restoreAll());
    }
}
