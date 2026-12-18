/*
 * SPDX-FileCopyrightText: 2026 Big Duckie
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */

package dev.bigduckie.picoconfig.neoforge;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLEnvironment;

import dev.bigduckie.picoconfig.PicoConfigMod;

/**
 * NeoForge mod entrypoint for Pico Config.
 *
 * <p>Initializes shared code, registers sync networking and game events, and adds client
 * handlers on a physical client.
 */
@Mod(PicoConfigMod.MOD_ID)
public final class PicoConfigNeoForge {
    /**
     * Runs common setup and registers NeoForge sync hooks.
     */
    public PicoConfigNeoForge(IEventBus modEventBus) {
        // Run our common setup.
        PicoConfigMod.init();

        PicoConfigNeoForgeSync.registerPayloads(modEventBus);
        PicoConfigNeoForgeSync.registerGameEvents();

        if (FMLEnvironment.dist == Dist.CLIENT) {
            PicoConfigNeoForgeClient.register();
        }
    }
}
