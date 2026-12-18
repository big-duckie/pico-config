/*
 * SPDX-FileCopyrightText: 2026 Big Duckie
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */

package dev.bigduckie.picoconfig.fabric;

import dev.bigduckie.picoconfig.spi.PicoConfigPlatform;
import net.fabricmc.api.EnvType;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.file.Path;

/**
 * Fabric implementation of platform services backed by {@link FabricLoader}.
 */
public final class PicoConfigFabricPlatform implements PicoConfigPlatform {
    /**
     * Returns the Fabric config directory.
     */
    @Override
    public Path configDirectory() {
        return FabricLoader.getInstance().getConfigDir();
    }

    /**
     * Returns whether the current environment is a client.
     */
    @Override
    public boolean isClient() {
        return FabricLoader.getInstance().getEnvironmentType() == EnvType.CLIENT;
    }
}
