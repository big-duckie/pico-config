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
    Path configDirectory();

    boolean isClient();
}
