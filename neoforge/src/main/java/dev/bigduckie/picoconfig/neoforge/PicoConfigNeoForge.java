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

@Mod(PicoConfigMod.MOD_ID)
public final class PicoConfigNeoForge {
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
