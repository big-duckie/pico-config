/*
 * SPDX-FileCopyrightText: 2026 Big Duckie
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */

package dev.bigduckie.picoconfig;

/**
 * Forwards loader lifecycle events into the common config state.
 *
 * <p>Platform entrypoints call these methods when a server starts or stops.
 */
public final class PicoConfigLifecycle {
    private PicoConfigLifecycle() {
    }

    /**
     * Loads pending SERVER configs for the starting server.
     */
    public static void serverStarting() {
        PicoConfig.onServerStarting();
    }

    /**
     * Deactivates SERVER configs and drops their cached values after the server stops.
     */
    public static void serverStopped() {
        PicoConfig.onServerStopped();
    }
}
