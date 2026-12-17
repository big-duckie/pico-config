/*
 * SPDX-FileCopyrightText: 2026 Big Duckie
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */

package dev.bigduckie.picoconfig.neoforge;

import dev.bigduckie.picoconfig.PicoConfigLifecycle;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStartingEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

import dev.bigduckie.picoconfig.PicoConfigMod;

@Mod(PicoConfigMod.MOD_ID)
public final class PicoConfigNeoForge {
    public PicoConfigNeoForge() {
        // Run our common setup.
        PicoConfigMod.init();

        NeoForge.EVENT_BUS.addListener(ServerStartingEvent.class, event -> PicoConfigLifecycle.serverStarting());
        NeoForge.EVENT_BUS.addListener(ServerStoppedEvent.class, event -> PicoConfigLifecycle.serverStopped());
    }
}
