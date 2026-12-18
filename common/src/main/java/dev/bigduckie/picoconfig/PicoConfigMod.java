/*
 * SPDX-FileCopyrightText: 2026 Big Duckie
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */

package dev.bigduckie.picoconfig;

/**
 * Holds the common mod id and common initialization entrypoint.
 */
public final class PicoConfigMod {
    /** Namespace used for mod resources and network payload ids. */
    public static final String MOD_ID = "pico_config";

    /**
     * Runs common initialization from each loader entrypoint.
     */
    public static void init() {
        // Write common init code here.
    }
}
