/*
 * SPDX-FileCopyrightText: 2026 Big Duckie
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */

package dev.bigduckie.picoconfig.spi;

import dev.bigduckie.picoconfig.network.SyncPayload;

/**
 * Loader-specific transport used to broadcast a config update to eligible players.
 */
public interface ConfigSyncTransport {
    /**
     * Sends a config update to every connected client that accepts config syncs.
     *
     * <p>The caller catches exceptions and logs them. A failed broadcast does not abort
     * config saving.
     */
    void broadcast(SyncPayload payload);
}
