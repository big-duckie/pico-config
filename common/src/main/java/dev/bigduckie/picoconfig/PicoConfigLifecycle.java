/*
 * SPDX-FileCopyrightText: 2026 Big Duckie
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */

package dev.bigduckie.picoconfig;

/**
 * Platform entrypoints call these hooks when server lifecycle events occur.
 */
public final class PicoConfigLifecycle {
    private PicoConfigLifecycle() {
    }

    public static void serverStarting() {
        PicoConfig.onServerStarting();
    }

    public static void serverStopped() {
        PicoConfig.onServerStopped();
    }
}
