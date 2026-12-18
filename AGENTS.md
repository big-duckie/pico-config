# AGENTS.md

Pico Config is a lightweight, JiJ-friendly multiplatform config library built with Architectury (Fabric + NeoForge), backed by Night Config. It is derived from Omega Config (`../omega-config/`), but that project is Fabric-only/Gson-based; use it only as API inspiration, not build/module layout.

## Modules and wiring

- `common/`: loader-agnostic code and resources. Root package `dev.bigduckie.picoconfig`; common entrypoint is `PicoConfigMod.init()`.
- `fabric/`: Fabric entrypoints (`PicoConfigFabric`, `PicoConfigFabricClient`) call into common; `fabric.mod.json` expands `${version}`.
- `neoforge/`: NeoForge `@Mod` entrypoint (`PicoConfigNeoForge`) calls into common; `META-INF/neoforge.mods.toml` expands `${version}`.
- Platform jars bundle `common` through the `shadowBundle` configuration and `shadowJar`/`remapJar`; do not hand-edit build outputs.
- Versions/Minecraft/Parchment/dependency versions live in root `gradle.properties`. `neoforge/gradle.properties` sets `loom.platform = neoforge`.

## Night Config packaging (important)

- Night Config (`core`, `toml`) is `compileOnly` in `common/build.gradle`.
- Fabric explicitly bundles Night Config via `include(implementation(...))` in `fabric/build.gradle`.
- NeoForge intentionally does **not** bundle Night Config because NeoForge ships it with the loader. Do not add an `include`/shadow dependency for it to NeoForge.

## Commands

Use Java 21; Gradle wrapper is 9.5.1.

- Build all platforms: `./gradlew build`
- Build one loader: `./gradlew :fabric:build` or `./gradlew :neoforge:build`
- Run a dev client: `./gradlew :fabric:runClient` or `./gradlew :neoforge:runClient`
- Run a dev server: `./gradlew :fabric:runServer` or `./gradlew :neoforge:runServer`

TODO: Add automated tests for config mapping, lifecycle, syncing, and packaging. There is currently no test suite configured. `fabric` has Mod Menu and Forge Config API Port as local runtime mods for compatibility testing; they are not library dependencies.

## Conventions

- License is LGPL-3.0-or-later; source files start with the existing `SPDX-FileCopyrightText` / `SPDX-License-Identifier` header.
- No mixin configuration is currently used. Do not declare `pico_config.mixins.json` in loader metadata unless a mixin config is added.
- Keep the library lightweight: avoid adding unnecessary runtime dependencies to `common` or platform jars.
