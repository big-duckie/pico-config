/*
 * SPDX-FileCopyrightText: 2026 Big Duckie
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */

package dev.bigduckie.picoconfig.neoforge;

import dev.bigduckie.picoconfig.PicoConfigSync;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.common.NeoForge;

public final class PicoConfigNeoForgeClient {
    private PicoConfigNeoForgeClient() {
    }

    public static void register() {
        NeoForge.EVENT_BUS.addListener(ClientPlayerNetworkEvent.LoggingOut.class, event -> PicoConfigSync.restoreAll());
    }
}
