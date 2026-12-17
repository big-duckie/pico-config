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

public interface Config {

    /**
     * Writes this configuration file instance to disk.
     * Useful for saving modified values during runtime.
     */
    @SuppressWarnings({"unchecked", "unused"})
    default void save() {
        PicoConfig.writeConfig((Class<Config>) getClass(), this);
    }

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
     * @return true if this {@link Config} has any values that should be synced to the client
     */
    @SuppressWarnings("unused")
    default boolean hasAnySyncable() {
        boolean hasSyncingField = Arrays.stream(getClass().getDeclaredFields())
                .anyMatch(field -> field.isAnnotationPresent(Syncing.class));
        return hasSyncingField || getClass().isAnnotationPresent(Syncing.class);
    }

    /**
     * Returns the name of this config, which is used as the base name of the config file on disk.
     *
     * @return the base name of the config file
     */
    String getName();

    /**
     * Returns the modid associated with this configuration class, or {@code null} if none.
     *
     * @return the modid of the mod associated with this config, or {@code null}
     */
    @SuppressWarnings("unused")
    @Nullable
    default String getModid() {
        return null;
    }

    /**
     * Returns the file extension of this config.
     *
     * <p>Pico Config always reads and writes TOML, regardless of the extension.
     *
     * @return the file extension of this config
     */
    default String getExtension() {
        return "toml";
    }

    /**
     * Returns the directory of this config, relative to the instance config directory.
     *
     * @return the directory of this config
     */
    default String getDirectory() {
        return "";
    }

    /**
     * Returns the type of this config. Defaults to {@link ConfigType#COMMON} for compatibility
     * with configs written for Omega Config.
     *
     * @return the type of this config
     */
    default ConfigType getType() {
        return ConfigType.COMMON;
    }
}
