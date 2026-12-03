# Repository Guidelines

## Project Structure & Module Organization

This is a client-side Minecraft Forge 1.8.9 mod. Production Java code is under `src/main/java/dev/myah/`, organized by responsibility: `core`, `api`, `player`, `account`, `config`, `ui`, `render`, `scripting`, `bedwars`, `alert`, and `anticheat`. Tests are under `src/test/java/` and mirror production packages. Runtime resources, including the mod descriptor and Quicksand font, are under `src/main/resources/`. Lua/JavaScript examples are in `examples/scripts/`; scripting documentation is in `docs/scripting.md`.

## Build, Test, and Development Commands

Use Java 8 with the included Gradle wrapper; ForgeGradle 2.1 is not compatible with modern Gradle/JDK combinations.

```bat
gradlew.bat test
gradlew.bat build
```

`test` compiles and runs the JUnit suite. `build` produces the distributable jar in `build/libs/`. For PowerShell when `JAVA_HOME` points elsewhere:

```powershell
$env:JAVA_HOME='C:\Program Files\Eclipse Adoptium\jdk-8.0.502.7-hotspot'; .\gradlew.bat test
```

Minecraft development runs use the configured Forge `runDir` (`run/`).

## Release Versioning

Use the daily release format `YYMMDD-main (beta)`. On a new calendar day, update both the Gradle `version` in `build.gradle` and `MyahMod.VERSION` before producing a build.

## Coding Style & Naming Conventions

Target Java 8. Use four-space indentation, braces for control blocks, `UpperCamelCase` classes, `lowerCamelCase` methods/fields, and descriptive package names. Reuse existing services and UI components before adding abstractions. Keep network, disk, and parsing work off the client/render thread; preserve graceful failure and secret redaction patterns.

## On New Chat

When a clean / new chat is opened, inspect the codebase, look at the map, learn it and update the preexisting map of it for future chats.

## Testing Guidelines

Tests use JUnit 4. Name classes `*Test` and methods after observable behavior, such as `protectsRatiosAgainstZeroDeaths`. Add focused tests for parsers, normalization, provider transformations, and other deterministic logic. Run `gradlew.bat test` before submitting changes.

## Security & Configuration

Never commit API keys, refresh tokens, or local account secrets. Runtime data is stored under `config/myah/`; credentials are separate from normal settings. Do not log authorization headers or secret values. Script changes must retain the intentionally restricted API—no Java, filesystem, process, session-token, or network access.

## Commits & Pull Requests

No usable Git history is present in this checkout, so no established commit convention can be inferred. Use short imperative subjects, explain behavior changes and tests in pull requests, and include screenshots for UI changes.
