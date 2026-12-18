/*
 * SPDX-FileCopyrightText: 2026 Big Duckie
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */

package dev.bigduckie.picoconfig.spi;

import java.nio.file.Path;

/**
 * Loader-specific services required by the common config implementation.
 *
 * <p>Implementations are discovered through {@link java.util.ServiceLoader}.
 */
public interface PicoConfigPlatform {
    /**
     * Returns the root config directory for the running loader.
     */
    Path configDirectory();

    /**
     * Returns whether this process runs on the client.
     *
     * @return {@code true} on a physical or integrated client, {@code false} on a dedicated server
     */
    boolean isClient();
}
