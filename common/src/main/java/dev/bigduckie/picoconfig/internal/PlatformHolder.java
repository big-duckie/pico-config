/*
 * SPDX-FileCopyrightText: 2026 Big Duckie
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */

package dev.bigduckie.picoconfig.internal;

import dev.bigduckie.picoconfig.spi.PicoConfigPlatform;

import java.util.ServiceLoader;

/**
 * Finds and caches the active platform implementation.
 *
 * <p>Uses {@link ServiceLoader} on first access, so each loader jar must register its
 * {@link PicoConfigPlatform} service provider.
 */
public final class PlatformHolder {
    private static volatile PicoConfigPlatform platform;

    private PlatformHolder() {
    }

    /**
     * Returns the cached platform implementation.
     *
     * @throws IllegalStateException if no platform implementation is on the classpath
     */
    public static PicoConfigPlatform get() {
        PicoConfigPlatform current = platform;
        if (current == null) {
            synchronized (PlatformHolder.class) {
                current = platform;
                if (current == null) {
                    current = ServiceLoader.load(PicoConfigPlatform.class).findFirst()
                            .orElseThrow(() -> new IllegalStateException(
                                    "No Pico Config platform implementation was found on the classpath"));
                    platform = current;
                }
            }
        }
        return current;
    }
}
