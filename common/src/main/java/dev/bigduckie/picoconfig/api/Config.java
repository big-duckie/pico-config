/*
 * SPDX-FileCopyrightText: 2026 Big Duckie
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */

package dev.bigduckie.picoconfig.api;

import dev.bigduckie.picoconfig.PicoConfig;
import dev.bigduckie.picoconfig.internal.ConfigMapper;
import net.minecraft.nbt.CompoundTag;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.Arrays;

/**
 * Defines a config backed by a TOML file.
 *
 * <p>Fields must not be {@code static} or {@code transient}. The config class needs a
 * no-argument constructor so the loader can create instances.
 */
public interface Config {

    /**
     * Writes this config to its file and broadcasts changes when this side is active.
     */
    @SuppressWarnings({"unchecked", "unused"})
    default void save() {
        PicoConfig.writeConfig((Class<Config>) getClass(), this);
    }

    /**
     * Reloads this config from its file, updating the values in memory.
     *
     * <p>The reload is atomic: if the file cannot be read or decoded, the current in-memory
     * values are kept and the file is left untouched by this call. A failed reload does not
     * block {@link #save()}.
     *
     * @return {@code true} if the config was reloaded, or {@code false} if it is not
     * registered, is inactive on this side, or the file could not be loaded
     */
    @SuppressWarnings("unused")
    default boolean reload() {
        return PicoConfig.reload(this);
    }

    /**
     * Builds an NBT tag with the config name and serialized values for network sync.
     *
     * <p>The tag includes only fields marked with {@link Syncing}. If the class itself is
     * annotated with {@link Syncing}, it includes all persisted fields.
     */
    @SuppressWarnings("unused")
    default CompoundTag writeSyncingTag() {
        CompoundTag tag = new CompoundTag();
        tag.putString("ConfigName", getName());

        if (getClass().isAnnotationPresent(Syncing.class)) {
            tag.putString("Serialized", ConfigMapper.writeToString(this, field -> true));
            tag.putBoolean("AllSync", true);
        } else {
            tag.putString("Serialized", ConfigMapper.writeToString(this, Config::isSyncable));
            tag.putBoolean("AllSync", false);
        }

        return tag;
    }

    private static boolean isSyncable(Field field) {
        return !Modifier.isStatic(field.getModifiers())
                && !Modifier.isTransient(field.getModifiers())
                && field.isAnnotationPresent(Syncing.class);
    }

    /**
     * Returns whether this config class or any declared field is annotated with {@link Syncing}.
     */
    @SuppressWarnings("unused")
    default boolean hasAnySyncable() {
        boolean hasSyncingField = Arrays.stream(getClass().getDeclaredFields())
                .anyMatch(field -> field.isAnnotationPresent(Syncing.class));
        return hasSyncingField || getClass().isAnnotationPresent(Syncing.class);
    }

    /**
     * Returns the base file name without the type suffix or extension.
     */
    String getName();

    /**
     * Returns the mod id used to match synced configs.
     *
     * @return the mod id, or {@code null} when unset
     */
    @SuppressWarnings({"unused", "SameReturnValue"})
    @Nullable
    default String getModid() {
        return null;
    }

    /**
     * Returns the file extension without a leading dot.
     *
     * @return the extension, defaulting to {@code "toml"}
     */
    @SuppressWarnings("SameReturnValue")
    default String getExtension() {
        return "toml";
    }

    /**
     * Returns a subdirectory relative to the config directory.
     *
     * @return the subdirectory, defaulting to an empty string for the root
     */
    @SuppressWarnings("SameReturnValue")
    default String getDirectory() {
        return "";
    }

    /**
     * Returns the config type that controls side activation.
     *
     * @return the config type, defaulting to {@link ConfigType#COMMON}
     */
    @SuppressWarnings("SameReturnValue")
    default ConfigType getType() {
        return ConfigType.COMMON;
    }
}
