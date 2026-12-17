/*
 * SPDX-FileCopyrightText: 2026 Big Duckie
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */

package dev.bigduckie.picoconfig.neoforge;

import net.neoforged.fml.common.Mod;

import dev.bigduckie.picoconfig.PicoConfigMod;

@Mod(PicoConfigMod.MOD_ID)
public final class PicoConfigNeoForge {
    public PicoConfigNeoForge() {
        // Run our common setup.
        PicoConfigMod.init();
    }
}
