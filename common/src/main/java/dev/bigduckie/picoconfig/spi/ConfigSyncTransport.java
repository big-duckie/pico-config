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
    void broadcast(SyncPayload payload);
}
