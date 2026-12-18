/*
 * SPDX-FileCopyrightText: 2026 Big Duckie
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */

package dev.bigduckie.picoconfig.fabric;

import net.fabricmc.api.ModInitializer;

import dev.bigduckie.picoconfig.PicoConfigMod;

/**
 * Fabric mod entrypoint for Pico Config.
 *
 * <p>Runs common initialization and registers Fabric networking and server lifecycle hooks.
 */
public final class PicoConfigFabric implements ModInitializer {
    /**
     * Initializes shared code and Fabric sync integration.
     */
    @Override
    public void onInitialize() {
        // This code runs as soon as Minecraft is in a mod-load-ready state.
        // However, some things (like resources) may still be uninitialized.
        // Proceed with mild caution.

        // Run our common setup.
        PicoConfigMod.init();
        PicoConfigFabricSync.initCommon();
    }
}
