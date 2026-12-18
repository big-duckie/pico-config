/*
 * SPDX-FileCopyrightText: 2026 Big Duckie
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */

package dev.bigduckie.picoconfig.internal;

/**
 * Signals that converting between a config file and a config object failed.
 *
 * <p>Messages include the dotted field path where the failure happened.
 */
public final class ConfigMappingException extends RuntimeException {
    public ConfigMappingException(String message) {
        super(message);
    }

    public ConfigMappingException(String message, Throwable cause) {
        super(message, cause);
    }
}
