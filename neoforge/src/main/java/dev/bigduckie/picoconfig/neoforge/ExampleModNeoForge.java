package dev.bigduckie.picoconfig.neoforge;

import net.neoforged.fml.common.Mod;

import dev.bigduckie.picoconfig.ExampleMod;

@Mod(ExampleMod.MOD_ID)
public final class ExampleModNeoForge {
    public ExampleModNeoForge() {
        // Run our common setup.
        ExampleMod.init();
    }
}
