# Changelog

## Unreleased

### Added

- Added native Forge 1.8.9 runtime loading through LaunchClassLoader and launcher selectors `--client forge|oneclient|auto`.

- Added **Client** to both Overview layouts, using the running client's reported brand.
- Added **Myah Launcher**, a self-contained Windows CLI app that automatically finds a compatible already-running OneClient instance, with instance/PID selection, listing and optional waiting. It does not start a game or launcher.

- Added a separate runtime attach agent for OneClient 1.8.9 with Forge Compat, including game-thread initialization, existing-connection integration, cached release copies, and repeated-attach protection. See `docs/runtime-loading.md`.

- Added the configurable **SnipeAlert** module under Game. It can alert on BedWars FKDR, provider tags, nick status, selected username patterns, recent Minecraft name changes, and unusual team star distributions in four-team/four-player BedWars games.
- Cached each player's first known team assignment for the current game so teammates remain consistently excluded and team composition does not shift if scoreboard data changes.
- Added a movable Watermark with **Myah.** text in Minecraft's built-in font and the bundled Sigma Jello logo styles. Style and scale are configurable, and Move HUD uses each style's actual dimensions.

### Changed

- Resolve native Forge `jar:` resource locations and recognize both Prism game-directory layouts during instance selection.

- Render HUD dividers through Myah's immediate OpenGL path and initialize 2D overlay state before drawing, fixing missing Session Stats/Resource Count contents on OneClient.
- Install the runtime ViewModel transform inside the held-item renderer's matrix scope.
- Detect an already-loaded older Myah build and request a restart instead of reporting that its replacement was loaded.

- Fixed Myah Launcher rejecting a running OneClient instance when Forge Compat had no startup Forge mods. Readiness now uses the Minecraft instance, with a repaired agent entry point that can load into a process retaining the earlier agent.

- Skip optional Forge display-name cache invalidation on compatibility clients that omit it, and keep failed UI image decoding from crashing the ClickGUI.

- Replaced the former watermark panel, player-list expansion, and Magic Milk countdown with the minimal text/logo watermark. Vanilla player-list rendering is retained.
