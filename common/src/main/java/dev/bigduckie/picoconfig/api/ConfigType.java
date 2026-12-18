/*
 * SPDX-FileCopyrightText: 2026 Big Duckie
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */

package dev.bigduckie.picoconfig.api;

import java.util.Locale;

/**
 * Selects which side loads and saves a config.
 */
public enum ConfigType {
    /** Loads on both client and server. */
    COMMON,

    /** Loads on the client only. */
    CLIENT,

    /** Loads on the server only, after the server starts. */
    SERVER;

    private final String id = name().toLowerCase(Locale.ROOT);

    /**
     * Returns the lowercase type id used in file names and sync payloads.
     */
    public String id() {
        return id;
    }
}
