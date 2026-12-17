/*
 * SPDX-FileCopyrightText: 2026 Big Duckie
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */

package dev.bigduckie.picoconfig.internal;

import dev.bigduckie.picoconfig.spi.PicoConfigPlatform;

import java.util.ServiceLoader;

public final class PlatformHolder {
    private static volatile PicoConfigPlatform platform;

    private PlatformHolder() {
    }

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
