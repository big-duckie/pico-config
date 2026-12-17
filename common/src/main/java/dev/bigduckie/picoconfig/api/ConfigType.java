/*
 * SPDX-FileCopyrightText: 2026 Big Duckie
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */

package dev.bigduckie.picoconfig.api;

import java.util.Locale;

/**
 * The lifecycle and side a configuration belongs to.
 *
 * <p>The type is used as part of the file name, following NeoForge's convention of
 * {@code <name>-<type>.toml}, and controls when the configuration may be loaded or saved.
 */
public enum ConfigType {
    /** Loaded on both the client and the server. */
    COMMON,

    /** Loaded only on the physical client. */
    CLIENT,

    /** Loaded only while a server is running, including an integrated server. */
    SERVER;

    private final String id = name().toLowerCase(Locale.ROOT);

    /**
     * @return the lowercase identifier used in the configuration file name
     */
    public String id() {
        return id;
    }
}
