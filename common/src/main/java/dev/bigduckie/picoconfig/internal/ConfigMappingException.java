/*
 * SPDX-FileCopyrightText: 2026 Big Duckie
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */

package dev.bigduckie.picoconfig.internal;

public final class ConfigMappingException extends RuntimeException {
    public ConfigMappingException(String message) {
        super(message);
    }

    public ConfigMappingException(String message, Throwable cause) {
        super(message, cause);
    }
}
