/*
 * SPDX-FileCopyrightText: 2026 Big Duckie
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */

package dev.bigduckie.picoconfig.neoforge;

import dev.bigduckie.picoconfig.spi.PicoConfigPlatform;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.fml.loading.FMLPaths;

import java.nio.file.Path;

/**
 * NeoForge implementation of platform services backed by FML loading APIs.
 */
public final class PicoConfigNeoForgePlatform implements PicoConfigPlatform {
    /**
     * Returns the Forge config directory.
     */
    @Override
    public Path configDirectory() {
        return FMLPaths.CONFIGDIR.get();
    }

    /**
     * Returns whether the current distribution is a client.
     */
    @Override
    public boolean isClient() {
        return FMLEnvironment.dist == Dist.CLIENT;
    }
}
