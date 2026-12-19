# Pico Config

Pico Config is a lightweight, Jar-in-Jar-friendly configuration library for Minecraft mods on **Fabric** and **NeoForge** (Minecraft 1.21.1, Java 21). It stores configs as TOML files using [Night Config](https://github.com/TheElectronWill/night-config), maps them to plain Java fields with reflection, and supports optional server-to-client config syncing.

## Features

- Simple POJO-style config classes
- TOML files written to the platform config directory
- Config types for common, client-only, and server-only configs
- Field comments via `@Comment`
- Nested objects, collections, maps, arrays, and enums
- Optional server-to-client syncing via `@Syncing`
- Fabric and NeoForge support from a shared `common` module

## Installation

> The Maven repository URL is a placeholder and is intentionally left blank until the repository is set up.

### Gradle (Fabric)

```groovy
repositories {
    maven {
        url = "" // TODO: set the Pico Config Maven repository URL
    }
}

dependencies {
    modImplementation "dev.bigduckie.picoconfig:pico_config-fabric:${pico_config_version}"
}
```

Pico Config bundles Night Config for Fabric, so you do not need to add it yourself. If you want Pico Config to be bundled inside your own Fabric jar (Jar-in-Jar), add:

```groovy
dependencies {
    include modImplementation("dev.bigduckie.picoconfig:pico_config-fabric:${pico_config_version}")
}
```

### Gradle (NeoForge)

```groovy
repositories {
    maven {
        url = "" // TODO: set the Pico Config Maven repository URL
    }
}

dependencies {
    implementation "dev.bigduckie.picoconfig:pico_config-neoforge:${pico_config_version}"
}
```

NeoForge already ships Night Config, so Pico Config's NeoForge artifact does not bundle it. Do not add Night Config to your NeoForge dependencies yourself.

Declare a matching `pico_config_version` in `gradle.properties`, for example:

```properties
pico_config_version=1.0.0
```

You can also depend on the shared APIs directly for common/Architectury modules:

```groovy
dependencies {
    modImplementation "dev.bigduckie.picoconfig:pico_config-common:${pico_config_version}"
}
```

## Quick Start

### 1. Define a config class

Create a class that implements `dev.bigduckie.picoconfig.api.Config`. It must have a no-argument constructor. Persisted fields must not be `static` or `transient`.

```java
package com.example.mymod.config;

import dev.bigduckie.picoconfig.api.Comment;
import dev.bigduckie.picoconfig.api.Config;
import dev.bigduckie.picoconfig.api.ConfigType;

public final class MyModConfig implements Config {
    @Comment("Show welcome messages in chat.")
    public boolean welcomeMessages = true;

    @Comment("Maximum number of items a machine can store.")
    public int maxStoredItems = 64;

    @Comment("Log extra debug information.")
    public boolean debug = false;

    public ExampleSettings settings = new ExampleSettings();

    public MyModConfig() {
    }

    @Override
    public String getName() {
        return "my_mod";
    }

    @Override
    public String getModid() {
        return "my_mod";
    }

    @Override
    public ConfigType getType() {
        return ConfigType.COMMON;
    }

    public static final class ExampleSettings {
        @Comment("Machine tick delay in ticks.")
        public int tickDelay = 20;

        @Comment("Optional label shown in the machine GUI.")
        public String label = "Machine";

        public ExampleSettings() {
        }
    }
}
```

### 2. Register the config

Register the config during mod initialization. Registration loads the file (or creates it with default values) when the config type is active on the current side.

```java
import dev.bigduckie.picoconfig.PicoConfig;

public final class MyMod {
    public static MyModConfig CONFIG;

    public static void init() {
        CONFIG = PicoConfig.register(MyModConfig.class);
    }
}
```

With `getName()` returning `"my_mod"` and the default/common type, the file is written to:

```text
config/my_mod-common.toml
```

### 3. Use the values

```java
if (MyMod.CONFIG.debug) {
    // ...
}

int limit = MyMod.CONFIG.settings.tickDelay;
```

When you change a value in code, call `save()` to write it back to disk:

```java
MyMod.CONFIG.maxStoredItems = 128;
MyMod.CONFIG.save();
```

## Config Options

`Config` provides these methods with sensible defaults:

| Method           | Default             | Purpose                                                                                        |
|------------------|---------------------|------------------------------------------------------------------------------------------------|
| `getName()`      | required            | Base name used in the file name.                                                               |
| `getModid()`     | `null`              | Mod id used to match sync payloads. Required and must be non-blank if the config uses syncing. |
| `getType()`      | `ConfigType.COMMON` | Side activation: `COMMON`, `CLIENT`, or `SERVER`.                                              |
| `getDirectory()` | `""`                | Subdirectory under the config directory.                                                       |
| `getExtension()` | `"toml"`            | File extension without a leading dot.                                                          |

File names follow the pattern:

```text
<name>-<type>.<extension>
```

For example, `getName() = "my_mod"`, `getType() = ConfigType.SERVER`, and the default extension produce:

```text
config/my_mod-server.toml
```

### Config types

- `COMMON` loads and saves on both client and server.
- `CLIENT` loads and saves only on the physical client.
- `SERVER` loads when the server starts, resets to defaults when the server stops, and is deactivated while no server is running.

If a config file fails to load, Pico Config logs the error, keeps the default values, and refuses to overwrite the broken file. Fix or remove the file, then call `reload()` or restart.

## Supported Field Types

- Primitives and boxed numbers, `boolean`/`Boolean`, `char`/`Character`
- `String` and enums
- Collections (`List`, `Set`, and concrete implementations)
- Maps (encoded as TOML tables)
- Arrays
- `Object` (decoded into untyped maps/lists/scalars)
- Nested objects with a no-argument constructor

TOML cannot represent `null`, so `null` values are skipped when writing, and `null` entries in collections/arrays or null map keys throw a mapping error.

Map keys may be `String`, boxed primitives, or enums. They are stored as TOML table keys and decoded back to the declared key type. Maps with `Object` or raw keys must use `String` keys; other key types throw a mapping error.

## Comments

Use `@Comment` on a field to write a comment above it in the TOML file. Existing comments in the file are preserved.

```java
@Comment("Enable the feature.")
public boolean enabled = true;
```

## Syncing Server Values to the Client

Mark fields with `@Syncing` to send their values from the server to connected clients:

```java
import dev.bigduckie.picoconfig.api.Config;
import dev.bigduckie.picoconfig.api.ConfigType;
import dev.bigduckie.picoconfig.api.Syncing;

public final class ServerRulesConfig implements Config {
    @Syncing
    public boolean allowPvp = true;

    @Syncing
    public int maxHomes = 3;

    public String localOnlyNote = "not synced";

    @Override
    public String getName() {
        return "my_mod_rules";
    }

    @Override
    public String getModid() {
        return "my_mod";
    }

    @Override
    public ConfigType getType() {
        return ConfigType.COMMON;
    }

    public ServerRulesConfig() {
    }
}
```

Annotating the whole class with `@Syncing` syncs all persisted fields:

```java
@Syncing
public final class SyncedConfig implements Config {
    public boolean featureEnabled = true;
    // all persisted fields sync
}
```

How syncing behaves:

- On join, the server sends the current values of active `COMMON`/`SERVER` configs with syncable fields.
- On the client, received values are applied to the matching config. Configs are matched by `getModid()`, `getName()`, and `getType()`. Synced configs must use a non-blank mod id, and that identity must be unique among registered configs.
- When the server changes and saves a config, updated values are broadcast to clients.
- The client keeps its own local values for synced fields so it can restore them when leaving the server. Local files are not overwritten with server values.
- If client code changes a synced field and calls `save()`, the new local value is written to disk, but the in-memory value is restored to the server's value while still connected. The saved local value is used after disconnecting.
- Payloads are ignored if the config is not registered on the client, the protocol version differs, the data is malformed, or the payload revision is older than the last applied revision.

## Saving and Lifecycle Notes

- `config.save()` writes the config to its file. On an active server, changes to syncable configs are also broadcast to clients.
- `config.reload()` reads the config file back into the registered instance and returns `true` on success. `PicoConfig.reloadAll()` reloads every active registered config and returns the number that succeeded.
- Reloading is atomic per config: values are decoded before being applied, so a failed reload keeps the current in-memory values, returns `false`, and does not block `save()`. Callers decide whether to retry, ignore the failure, or overwrite the file.
- Reloading an inactive config (for example a `SERVER` config while no server is running) logs a warning and returns `false`. Reloading an unregistered instance is not supported.
- A successful reload repairs a config whose initial load failed and allows it to be saved again without restarting.
- On an active server, reloading a syncable `COMMON` or `SERVER` config broadcasts the new values to clients. On a client receiving synced values from a server, reloading updates the saved local values for synced fields without replacing the server values currently in memory.
- Unregistered config instances can still be saved directly, unless their path is managed by a registered config. Registering is recommended so load/error handling applies.
- `SERVER` configs registered before the server starts are loaded when the server starts and reset to defaults and deactivated when it stops.
- Loader entrypoints (`PicoConfigFabric` / `PicoConfigNeoForge`) handle loader networking and lifecycle hooks; most mods only need to call `PicoConfig.register(...)`.
- A failed load keeps defaults in memory and blocks writes to the original file to avoid overwriting a broken config.

## Building From Source

Requires Java 21. The project uses the Gradle wrapper (Gradle 9.5.1).

```bash
./gradlew build
./gradlew :fabric:build
./gradlew :neoforge:build
```

Run a development client or server:

```bash
./gradlew :fabric:runClient
./gradlew :fabric:runServer
./gradlew :neoforge:runClient
./gradlew :neoforge:runServer
```

## License

Pico Config is licensed under LGPL-3.0-or-later.

## How LLMs Were Used

Large language models (LLMs) were used as assistive tools during development, with human review and testing of the final result. Specifically:

- **Debugging:** LLMs helped analyze error logs, reason through reflection and config-mapping edge cases, review sync and lifecycle behavior, and suggest fixes for build and runtime issues encountered during Fabric and NeoForge testing.
- **Documentation:** LLMs helped draft and refine this README, APIs/Javadoc descriptions, and usage examples so the public API was easier to understand.

All LLM-assisted output was reviewed, edited, and validated by the project maintainer; the library's design and final behavior remain human-directed.
