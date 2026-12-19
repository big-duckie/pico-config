/*
 * SPDX-FileCopyrightText: 2026 Big Duckie
 * SPDX-License-Identifier: LGPL-3.0-or-later
 */

package dev.bigduckie.picoconfig;

import com.electronwill.nightconfig.core.CommentedConfig;
import com.electronwill.nightconfig.core.UnmodifiableConfig;
import com.electronwill.nightconfig.core.io.ConfigWriter;
import com.electronwill.nightconfig.core.io.WritingException;
import com.electronwill.nightconfig.core.io.WritingMode;
import com.electronwill.nightconfig.toml.TomlFormat;
import dev.bigduckie.picoconfig.api.Config;
import dev.bigduckie.picoconfig.api.ConfigType;
import dev.bigduckie.picoconfig.internal.ConfigMapper;
import dev.bigduckie.picoconfig.internal.PlatformHolder;
import dev.bigduckie.picoconfig.network.SyncPayload;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.IOException;
import java.io.Reader;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Predicate;

/**
 * Loads, registers, and saves config files for the common module.
 *
 * <p>All state changes go through a shared lock. Config files live under the platform
 * config directory and use the file name pattern
 * {@code <name>-<type>.<extension>}.
 */
public final class PicoConfig {
    /** Namespace used for mod resources and network payload ids. */
    public static final String MOD_ID = "pico_config";
    private static final Logger LOGGER = LogManager.getLogger(PicoConfig.class);
    static final Object LOCK = new Object();
    private static final Map<Config, Registration> REGISTRATIONS = new IdentityHashMap<>();
    private static final List<Config> CONFIGURATIONS = new ArrayList<>();
    private static final Set<Path> CLAIMED_PATHS = new HashSet<>();
    private static volatile boolean serverRunning;

    private PicoConfig() {
    }

    /**
     * Creates and registers a config instance from its class.
     *
     * <p>Loads the file when the config type is active on this side. Inactive configs keep
     * their default values and load later when they become active. A failed load keeps
     * defaults and blocks writes to the original file.
     *
     * @throws IllegalStateException if another config is already registered at the same path,
     *                               a syncable config has a blank mod id, or a sync identity
     *                               conflicts with another registered config
     */
    @SuppressWarnings("unused")
    public static <T extends Config> T register(Class<T> configClass) {
        Objects.requireNonNull(configClass, "configClass");

        T defaults = instantiateConfig(configClass);
        ConfigType type = Objects.requireNonNull(defaults.getType(), "Config type must not be null");
        Path path = getConfigPath(defaults);
        Path normalizedPath = path.toAbsolutePath().normalize();
        String name = defaults.getName();
        String modid = normalizeModid(defaults.getModid());
        boolean syncable = ConfigMapper.hasSyncableFields(defaults);

        T result;
        synchronized (LOCK) {
            if (CLAIMED_PATHS.contains(normalizedPath)) {
                throw new IllegalStateException("A config is already registered at " + normalizedPath);
            }
            validateSyncIdentity(name, modid, type, syncable);
            CLAIMED_PATHS.add(normalizedPath);

            if (isActive(type)) {
                LoadResult<T> loaded = loadIntoNewInstance(configClass, defaults, path);
                if (loaded.success()) {
                    Registration registration = new Registration(loaded.config(), path, name, modid, type,
                            loaded.tree(), false, true);
                    result = loaded.config();
                    REGISTRATIONS.put(result, registration);
                    CONFIGURATIONS.add(result);
                } else {
                    T fallback = instantiateConfig(configClass);
                    Registration registration = new Registration(fallback, path, name, modid, type,
                            null, true, true);
                    result = fallback;
                    REGISTRATIONS.put(result, registration);
                    CONFIGURATIONS.add(result);
                }
            } else {
                Registration registration = new Registration(defaults, path, name, modid, type,
                        null, false, false);
                result = defaults;
                REGISTRATIONS.put(result, registration);
                CONFIGURATIONS.add(result);
            }
        }

        return result;
    }

    /**
     * Writes a config to its file.
     *
     * <p>Registered configs skip saving when inactive or after a load failure. Synced
     * configs write local values for synced fields and keep received server values separate.
     * Unregistered instances write directly unless that path is already claimed by a
     * registered config.
     */
    public static <T extends Config> void writeConfig(Class<T> configClass, T instance) {
        Objects.requireNonNull(configClass, "configClass");
        Objects.requireNonNull(instance, "instance");

        SyncPayload broadcastPayload = null;
        synchronized (LOCK) {
            Registration registration = REGISTRATIONS.get(instance);
            if (registration == null) {
                writeUnregistered(instance);
                return;
            }

            if (!registration.active) {
                LOGGER.warn("Not saving config '{}' because its type {} is not active on this side",
                        instance.getName(), registration.type);
                return;
            }
            if (registration.loadFailed) {
                LOGGER.error("Not overwriting config file {} because it failed to load. Fix or remove the file, then reload the config or restart.",
                        registration.path);
                return;
            }

            CommentedConfig tree = registration.tree;
            if (tree == null) {
                if (Files.exists(registration.path)) {
                    try {
                        tree = readTree(registration.path);
                    } catch (Exception e) {
                        LOGGER.error("Not overwriting config file {} because it could not be read", registration.path, e);
                        return;
                    }
                } else {
                    tree = TomlFormat.newConfig();
                }
            }

            boolean savingSyncedConfig = registration.syncing;
            try {
                Object source = instance;
                if (savingSyncedConfig) {
                    Predicate<Field> filter = ConfigMapper.syncFilter(instance);
                    ConfigMapper.captureSyncedLocalChanges(registration.syncServer, instance,
                            registration.syncOriginal, filter);
                    Object localValues = ConfigMapper.deepCopy(instance);
                    ConfigMapper.copyFilteredState(registration.syncOriginal, localValues, filter);
                    source = localValues;
                }

                ConfigMapper.writeInto(tree, source);
                saveTree(registration.path, tree);
                registration.tree = tree;

                if (!savingSyncedConfig && serverRunning && registration.active
                        && (registration.type == ConfigType.COMMON || registration.type == ConfigType.SERVER)
                        && ConfigMapper.hasSyncableFields(instance)) {
                    broadcastPayload = PicoConfigSync.createPayload(instance);
                }
            } catch (Exception e) {
                LOGGER.error("Failed to save config file {}", registration.path, e);
            }
        }

        if (broadcastPayload != null) {
            PicoConfigSync.broadcastPayload(broadcastPayload);
        }
    }

    /**
     * Reloads a registered config from its file into the existing instance.
     *
     * <p>Values are decoded into a temporary instance before being applied, so a malformed
     * file leaves the current in-memory values unchanged. Reloading does not alter save
     * behavior: a failed reload returns {@code false} and callers decide whether to retry,
     * ignore it, or overwrite the file.
     *
     * <p>On a server, reloading an active syncable {@code COMMON} or {@code SERVER} config
     * broadcasts the new values to connected clients. On a client currently receiving synced
     * values from a server, reloaded synced fields update the saved local values without
     * replacing the server values currently in memory.
     *
     * @return {@code true} if the config was reloaded, or {@code false} if the instance is not
     * registered, its type is inactive on this side, or the file could not be loaded
     */
    public static boolean reload(Config instance) {
        Objects.requireNonNull(instance, "instance");

        SyncPayload broadcastPayload = null;
        synchronized (LOCK) {
            Registration registration = REGISTRATIONS.get(instance);
            if (registration == null) {
                LOGGER.warn("Not reloading unregistered config '{}'", instance.getName());
                return false;
            }
            if (!registration.active) {
                LOGGER.warn("Not reloading config '{}' because its type {} is not active on this side",
                        registration.config.getName(), registration.type);
                return false;
            }

            Path path = registration.path;
            CommentedConfig tree;
            Object loaded;
            try {
                tree = Files.exists(path) ? readTree(path) : TomlFormat.newConfig();
                loaded = instantiateConfig(registration.config.getClass());
                ConfigMapper.readInto(tree, loaded);
                applyReloaded(registration, loaded);
            } catch (Exception e) {
                LOGGER.error("Failed to reload config file {}. Keeping current values.", path, e);
                return false;
            }

            try {
                ConfigMapper.writeInto(tree, loaded);
                saveTree(path, tree);
            } catch (Exception e) {
                LOGGER.error("Config {} was reloaded, but could not be updated on disk", path, e);
            }

            registration.tree = tree;
            registration.loadFailed = false;

            if (serverRunning && registration.active
                    && (registration.type == ConfigType.COMMON || registration.type == ConfigType.SERVER)
                    && ConfigMapper.hasSyncableFields(instance)) {
                broadcastPayload = PicoConfigSync.createPayload(instance);
            }
        }

        if (broadcastPayload != null) {
            PicoConfigSync.broadcastPayload(broadcastPayload);
        }
        return true;
    }

    /**
     * Reloads every active registered config and returns how many reloaded successfully.
     *
     * <p>Each config reloads independently; a failure for one does not prevent others from
     * reloading.
     *
     * @return the number of configs that reloaded successfully
     */
    public static int reloadAll() {
        List<Config> activeConfigs;
        synchronized (LOCK) {
            activeConfigs = new ArrayList<>();
            for (Config config : CONFIGURATIONS) {
                Registration registration = REGISTRATIONS.get(config);
                if (registration != null && registration.active) {
                    activeConfigs.add(config);
                }
            }
        }

        int reloaded = 0;
        for (Config config : activeConfigs) {
            if (reload(config)) {
                reloaded++;
            }
        }
        return reloaded;
    }

    private static void applyReloaded(Registration registration, Object loaded) {
        if (registration.syncing && registration.syncOriginal != null) {
            Predicate<Field> filter = ConfigMapper.syncFilter(registration.config);
            ConfigMapper.copyFilteredState(loaded, registration.config, filter.negate());
            ConfigMapper.copyFilteredState(loaded, registration.syncOriginal, filter);
        } else {
            ConfigMapper.copyState(loaded, registration.config);
        }
    }

    /**
     * Returns the file path for a config under the platform config directory.
     *
     * @throws IllegalArgumentException if the config name is blank
     */
    public static Path getConfigPath(Config config) {
        Objects.requireNonNull(config, "config");

        String name = config.getName();
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Config name must not be blank");
        }
        ConfigType type = Objects.requireNonNull(config.getType(), "Config type must not be null");
        String extension = config.getExtension();
        if (extension == null || extension.isBlank()) {
            extension = "toml";
        }

        Path directory = PlatformHolder.get().configDirectory();
        String subDirectory = config.getDirectory();
        if (subDirectory != null && !subDirectory.isBlank()) {
            directory = directory.resolve(subDirectory);
        }

        return directory.resolve(name + "-" + type.id() + "." + extension);
    }

    /**
     * Returns whether the file for a config exists on disk.
     */
    @SuppressWarnings("unused")
    public static boolean configExists(Config config) {
        return Files.exists(getConfigPath(config));
    }

    /**
     * Returns an unmodifiable snapshot of all registered configs.
     */
    @SuppressWarnings("unused")
    public static List<Config> getRegisteredConfigurations() {
        synchronized (LOCK) {
            return List.copyOf(CONFIGURATIONS);
        }
    }

    /**
     * Returns registered COMMON and SERVER configs that are active on the server.
     */
    static List<Config> getActiveServerSyncConfigs() {
        synchronized (LOCK) {
            List<Config> configs = new ArrayList<>();
            for (Config config : CONFIGURATIONS) {
                Registration registration = REGISTRATIONS.get(config);
                if (registration != null && registration.active
                        && (registration.type == ConfigType.COMMON || registration.type == ConfigType.SERVER)) {
                    configs.add(config);
                }
            }
            return configs;
        }
    }

    /**
     * Returns the next monotonically increasing sync revision for a registered config.
     */
    static long nextSyncRevision(Config config) {
        synchronized (LOCK) {
            Registration registration = REGISTRATIONS.get(config);
            if (registration == null) {
                return 0L;
            }
            return ++registration.syncRevision;
        }
    }

    /**
     * Applies received sync values to a matching registered config on the client.
     *
     * <p>Saves the original local values on first sync so
     * {@link #restoreSyncedConfigs()} can put them back. Updates with a revision at or below
     * the last applied revision are ignored.
     */
    static void applySyncedConfig(String modid, String name, String typeId, long revision,
                                  UnmodifiableConfig source) {
        synchronized (LOCK) {
            Registration registration = findSyncRegistration(modid, name, typeId);
            if (registration == null) {
                LOGGER.debug("Ignoring synced config '{}' ({}) because it is not registered on this client",
                        name, typeId);
                return;
            }

            Config live = registration.config;
            if (!ConfigMapper.hasSyncableFields(live)) {
                return;
            }
            if (revision <= registration.lastAppliedSyncRevision) {
                LOGGER.debug("Ignoring outdated synced config '{}' ({}) at revision {} (already applied {})",
                        name, typeId, revision, registration.lastAppliedSyncRevision);
                return;
            }

            Predicate<Field> filter = ConfigMapper.syncFilter(live);
            Object baseline = ConfigMapper.deepCopy(live);
            if (registration.syncing) {
                ConfigMapper.copyFilteredState(registration.syncOriginal, baseline, filter);
            }

            Object candidate = ConfigMapper.deepCopy(baseline);
            ConfigMapper.readInto(source, candidate, filter);

            Object original = registration.syncing
                    ? registration.syncOriginal
                    : ConfigMapper.deepCopy(live);
            ConfigMapper.copyFilteredState(candidate, live, filter);
            registration.syncOriginal = original;
            registration.syncServer = ConfigMapper.deepCopy(candidate);
            registration.lastAppliedSyncRevision = revision;
            registration.syncing = true;
        }
    }

    /**
     * Restores local values for every config changed by syncing.
     */
    static void restoreSyncedConfigs() {
        synchronized (LOCK) {
            for (Registration registration : REGISTRATIONS.values()) {
                if (!registration.syncing) {
                    continue;
                }
                try {
                    ConfigMapper.copyFilteredState(registration.syncOriginal, registration.config,
                            ConfigMapper.syncFilter(registration.config));
                } catch (Exception e) {
                    LOGGER.error("Failed to restore client config '{}' after syncing", registration.config.getName(), e);
                } finally {
                    registration.syncOriginal = null;
                    registration.syncServer = null;
                    registration.lastAppliedSyncRevision = Long.MIN_VALUE;
                    registration.syncing = false;
                }
            }
        }
    }

    private static Registration findSyncRegistration(String modid, String name, String typeId) {
        String wantedModid = modid == null ? "" : modid;
        for (Registration registration : REGISTRATIONS.values()) {
            if (registration.syncModid.equals(wantedModid)
                    && registration.name.equals(name)
                    && registration.type.id().equals(typeId)) {
                return registration;
            }
        }
        return null;
    }

    /**
     * Marks the server as running and loads pending SERVER configs.
     */
    static void onServerStarting() {
        synchronized (LOCK) {
            if (serverRunning) {
                return;
            }
            serverRunning = true;
            for (Registration registration : REGISTRATIONS.values()) {
                if (registration.type == ConfigType.SERVER) {
                    loadPending(registration);
                }
            }
        }
    }

    /**
     * Marks the server as stopped and deactivates SERVER configs.
     */
    static void onServerStopped() {
        synchronized (LOCK) {
            serverRunning = false;
            for (Registration registration : REGISTRATIONS.values()) {
                if (registration.type == ConfigType.SERVER) {
                    try {
                        resetToDefaults(registration);
                    } catch (Exception e) {
                        LOGGER.error("Failed to reset server config '{}' after the server stopped",
                                registration.config.getName(), e);
                    }
                    registration.active = false;
                    registration.tree = null;
                }
            }
        }
    }

    private static void validateSyncIdentity(String name, String modid, ConfigType type, boolean syncable) {
        if (syncable && modid.isBlank()) {
            throw new IllegalStateException("Config '" + name
                    + "' has synced fields and must return a non-blank mod id");
        }

        for (Registration registration : REGISTRATIONS.values()) {
            boolean existingSyncable = ConfigMapper.hasSyncableFields(registration.config);
            if (!syncable && !existingSyncable) {
                continue;
            }
            if (modid.equals(registration.syncModid)
                    && name.equals(registration.name)
                    && type == registration.type) {
                throw new IllegalStateException("A config with sync identity modId='" + modid
                        + "', name='" + name + "', type=" + type.id()
                        + " is already registered");
            }
        }
    }

    private static String normalizeModid(String modid) {
        return modid == null ? "" : modid;
    }

    /**
     * Returns the stable sync identity captured when a config was registered.
     */
    static SyncMetadata syncMetadata(Config config) {
        synchronized (LOCK) {
            Registration registration = REGISTRATIONS.get(config);
            if (registration != null) {
                return new SyncMetadata(registration.syncModid, registration.name, registration.type);
            }
            ConfigType type = Objects.requireNonNull(config.getType(), "Config type must not be null");
            return new SyncMetadata(normalizeModid(config.getModid()), config.getName(), type);
        }
    }

    record SyncMetadata(String modid, String name, ConfigType type) {
    }

    private static boolean isActive(ConfigType type) {
        return switch (type) {
            case COMMON -> true;
            case CLIENT -> PlatformHolder.get().isClient();
            case SERVER -> serverRunning;
        };
    }

    private static <T extends Config> LoadResult<T> loadIntoNewInstance(Class<T> configClass, T defaults, Path path) {
        if (!Files.exists(path)) {
            CommentedConfig tree = TomlFormat.newConfig();
            try {
                ConfigMapper.writeInto(tree, defaults);
                saveTree(path, tree);
            } catch (Exception e) {
                LOGGER.error("Failed to create config file {}", path, e);
            }
            return new LoadResult<>(defaults, tree, true);
        }

        CommentedConfig tree;
        T loaded;
        try {
            tree = readTree(path);
            loaded = instantiateConfig(configClass);
            ConfigMapper.readInto(tree, loaded);
        } catch (Exception e) {
            LOGGER.error("Failed to load config file {}. Using default values without overwriting the file.", path, e);
            return new LoadResult<>(null, null, false);
        }

        try {
            ConfigMapper.writeInto(tree, loaded);
            saveTree(path, tree);
        } catch (Exception e) {
            LOGGER.error("Config {} was loaded, but could not be updated on disk", path, e);
        }
        return new LoadResult<>(loaded, tree, true);
    }

    private static void loadPending(Registration registration) {
        resetToDefaults(registration);
        Path path = registration.path;
        if (!Files.exists(path)) {
            CommentedConfig tree = TomlFormat.newConfig();
            try {
                ConfigMapper.writeInto(tree, registration.config);
                saveTree(path, tree);
            } catch (Exception e) {
                LOGGER.error("Failed to create config file {}", path, e);
            }
            registration.tree = tree;
            registration.active = true;
            registration.loadFailed = false;
            return;
        }

        CommentedConfig tree;
        Object loaded;
        try {
            tree = readTree(path);
            loaded = instantiateConfig(registration.config.getClass());
            ConfigMapper.readInto(tree, loaded);
            ConfigMapper.copyState(loaded, registration.config);
        } catch (Exception e) {
            LOGGER.error("Failed to load config file {}. Using default values without overwriting the file.", path, e);
            registration.tree = null;
            registration.active = true;
            registration.loadFailed = true;
            return;
        }

        try {
            ConfigMapper.writeInto(tree, loaded);
            saveTree(path, tree);
        } catch (Exception e) {
            LOGGER.error("Config {} was loaded, but could not be updated on disk", path, e);
        }
        registration.tree = tree;
        registration.active = true;
        registration.loadFailed = false;
    }

    private static void resetToDefaults(Registration registration) {
        Config defaults = instantiateConfig(registration.config.getClass());
        ConfigMapper.copyState(defaults, registration.config);
    }

    private static void writeUnregistered(Config instance) {
        Path path = getConfigPath(instance);
        Path normalizedPath = path.toAbsolutePath().normalize();
        if (CLAIMED_PATHS.contains(normalizedPath)) {
            LOGGER.error("Not saving unregistered config '{}' because {} is managed by a registered config",
                    instance.getName(), normalizedPath);
            return;
        }

        CommentedConfig tree;
        if (Files.exists(path)) {
            try {
                tree = readTree(path);
            } catch (Exception e) {
                LOGGER.error("Not overwriting config file {} because it could not be read", path, e);
                return;
            }
        } else {
            tree = TomlFormat.newConfig();
        }

        try {
            ConfigMapper.writeInto(tree, instance);
            saveTree(path, tree);
        } catch (Exception e) {
            LOGGER.error("Failed to save config file {}", path, e);
        }
    }

    private static CommentedConfig readTree(Path path) throws IOException {
        try (Reader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            return TomlFormat.instance().createParser().parse(reader);
        }
    }

    private static void saveTree(Path path, CommentedConfig tree) {
        if (path.getParent() != null) {
            try {
                Files.createDirectories(path.getParent());
            } catch (IOException e) {
                throw new WritingException("Failed to create config directory " + path.getParent(), e);
            }
        }

        ConfigWriter writer = TomlFormat.instance().createWriter();
        try {
            writer.write(tree, path, WritingMode.REPLACE_ATOMIC);
        } catch (WritingException e) {
            if (hasCause(e, AtomicMoveNotSupportedException.class)) {
                writer.write(tree, path, WritingMode.REPLACE);
            } else {
                throw e;
            }
        }
    }

    private static boolean hasCause(Throwable throwable, Class<? extends Throwable> type) {
        for (Throwable current = throwable; current != null; current = current.getCause()) {
            if (type.isInstance(current)) {
                return true;
            }
        }
        return false;
    }

    private static <T extends Config> T instantiateConfig(Class<T> configClass) {
        try {
            var constructor = configClass.getDeclaredConstructor();
            constructor.setAccessible(true);
            return constructor.newInstance();
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("No valid no-argument constructor found for: " + configClass.getName(), e);
        }
    }

    private static final class Registration {
        private final Config config;
        private final Path path;
        private final String name;
        private final String syncModid;
        private final ConfigType type;
        private CommentedConfig tree;
        private boolean loadFailed;
        private boolean active;
        private Object syncOriginal;
        private Object syncServer;
        private long syncRevision;
        private long lastAppliedSyncRevision = Long.MIN_VALUE;
        private boolean syncing;

        private Registration(Config config, Path path, String name, String syncModid, ConfigType type,
                             CommentedConfig tree, boolean loadFailed, boolean active) {
            this.config = config;
            this.path = path;
            this.name = name;
            this.syncModid = syncModid;
            this.type = type;
            this.tree = tree;
            this.loadFailed = loadFailed;
            this.active = active;
        }
    }

    private record LoadResult<T>(T config, CommentedConfig tree, boolean success) {
    }
}
