<p align="center">
  <img src="logo.png" alt="Myah" width="256">
</p>

<h1 align="center">Myah</h1>

<p align="center">
  A modern BedWars companion for Minecraft 1.8.9.
</p>

---

## About

Myah is a client-side overlay mod for Minecraft 1.8.9 built around BedWars play:
live game stats, teammate tracking, alerts, cosmetics, and a fully in-game
configuration GUI.

## Features

- **Overlay & HUD** — session stats, resource count, watermark, and multiple
  overlay themes (OG, Atmosphere, Grid, Mellow, Smooth, Tenacity).
- **BedWars awareness** — game state tracking, teammate stats, and compass
  hotbar handling.
- **Alerts** — configurable in-game alerts, including risk scoring for
  suspicious players.
- **Accounts** — multi-account manager with Microsoft OAuth, session-token,
  and cookie-file import, plus optional proxy support.
- **Cosmetics** — capes and cosmetic rendering.
- **Click GUI** — in-game configuration screen (default key: `I`, or `/myah gui`).
- **Discord Rich Presence** — optional local IPC presence; it never contacts
  Discord over the network.

## Building

Requirements: JDK 8 and Gradle (or the included wrapper).

```bash
./gradlew build
```

The release jar is written to `build/libs/`.

## Running

Load the built jar as a Forge 1.8.9 mod, or inject it into an already-running
client with the launcher:

```powershell
.\build\myah-launcher\"Myah Launcher.exe" --client forge    # or: --client oneclient
```

`--list` shows detected clients; `--pid <pid>` targets a specific process.
The launcher only attaches to processes that are already running.

Plain Lunar 1.8.9 has an experimental native compatibility build, verified with Myah's GUI open
and live tick/render delivery. To inspect a running Lunar JVM through the standard Attach API without
initializing Myah, use the launcher jar with a JDK that includes the Attach API:

```powershell
java -jar "build/libs/myah-launcher-261204-main (beta).jar" --client lunar --probe
```

Add `--pid <pid>` when multiple Lunar JVMs are running. The probe reports loaded classes,
class loader capabilities, and known Minecraft method names; it does not load the Myah mod,
change the game's class path, or enable runtime support. Missing Forge classes may also be
not-yet-loaded classes; the report alone does not establish compatibility. Without `--probe`,
`--client lunar` retains its existing install-for-next-start behavior unless `--runtime` is supplied.

For experimental runtime attachment to **Lunar 1.8.9 with its Forge loader**, use:

```powershell
java -jar "build/libs/myah-launcher-261204-main (beta).jar" --client lunar --runtime --mod "build/libs/myah-1.8.9-261204-main (beta).jar"
```

This path uses Ichor's public jar-loading method and requires an active Forge layer. It has
passed local loader-contract tests but has not yet been verified inside Forge-enabled Lunar. For
plain Lunar, use the separate MCP compatibility artifact below. Automatic target selection excludes
Lunar; selecting it for runtime attachment is explicit. Add `--pid <pid>` if more than one is running.

The live Lunar test found that its JVM starts with `-XX:+DisableAttachMechanism`, which rejects
the Java Attach API and also hides it from normal attach discovery. `--probe --pid <pid>` reports
that failure directly. The native Windows entry below can run the agent without changing that flag.

### Native Windows runtime entry

The x64 native loader uses the target JVM's JNI and instrumentation library to start the runtime
agent. Myah initialization, advancing tick/render counters, and `RocketClickGuiScreen` have been
verified inside plain Lunar 1.8.9 with Java attachment disabled. The normal Forge release jar
is not the plain Lunar artifact: use `myah-lunar-1.8.9-*.jar` for that client.

Build with the installed MSVC x64 tools and JDK JNI headers:

```powershell
$env:JAVA_HOME='C:\Program Files\Eclipse Adoptium\jdk-8.0.504.1-hotspot'
.\gradlew.bat test lunarTest build
.\scripts\build-native-loader.ps1 -OutputDirectory build/native-loader-261204-ui
.\scripts\test-native-loader.ps1 -NativeDirectory build/native-loader-261204-ui -AgentJar "build/libs/myah-runtime-agent-261204-main (beta).jar"
```

Probe an explicitly selected running Java process using the separate runtime agent jar:

```powershell
.\build\native-loader-261204-ui\myah-native-loader.exe <pid> "build/libs/myah-runtime-agent-261204-main (beta).jar" --probe
```

Inject the plain Lunar compatibility build, then open Myah's GUI:

```powershell
.\build\native-loader-261204-ui\myah-native-loader.exe <pid> "build/libs/myah-runtime-agent-261204-main (beta).jar" --mod "build/libs/myah-lunar-1.8.9-261204-main (beta).jar"
.\build\native-loader-261204-ui\myah-native-loader.exe <pid> "build/libs/myah-runtime-agent-261204-main (beta).jar" --open-gui
```

The plain build isolates Myah and its Forge API subset, and adapts ticks, HUD/menu drawing,
chat, local commands, connection state, GUI input, block interaction, debug text and name formatting.
Player rendering, camera and hand events use `LunarGameplayBridge`; ViewModel calls through the
game-visible relay. Single-player tests confirmed live camera/hand/player events and two cosmetic
layers. All 48 catalog entries passed UI/toggle smoke checks. Server, other-player and external-service
behavior still needs its matching environment; these checks do not establish full Forge parity.
Forge-enabled clients continue using the normal Forge artifact. The native loader
requires a matching x64 JVM and normal access under the same Windows user. The agent DLL stays
loaded until that JVM exits, so use a new output directory when rebuilding an in-use DLL.

### Packaged Lunar launcher (2026-12-04)

The Windows app image is `build/myah-launcher-261204-verified/Myah Launcher/`.
Keep the entire folder together. Double-click `Launch Myah in Lunar.cmd`, or run:

```powershell
& '.\build\myah-launcher-261204-verified\Myah Launcher\Myah Launcher.exe' --client lunar --runtime
```

It discovers running Lunar JVMs even when Java attachment is disabled, injects the bundled MCP
artifact, requires ready hooks and advancing client ticks, then opens Myah's GUI. Repeating the
same build is supported; changing the runtime build requires restarting Minecraft. `--list`,
`--pid <pid>` and `--probe` are available. Forge and OneClient retain their normal artifact paths.

Validation reports are under `build/reports/lunar-*-live.txt` and `lunar-final-probe.txt`.
The Java suites passed 412 normal tests and 7 compatibility-shim tests. The module report records
UI rendering and reversible local toggles; server/provider actions were not invoked in single-player.

## Configuration

Third-party service endpoints (user service, proxy list, Discord invite) live
in `dev.myah.config.MyahConfig`. Credentials and API keys are stored locally in
`credentials.json` by `CredentialsStore` — they are **not encrypted**, so keep
that file private and never commit it.

## Disclaimer

Use of third-party clients and mods may be restricted on some servers. You are
responsible for complying with the rules of any server you play on, as well as
the Minecraft EULA.

## License

See [LICENSE](LICENSE).
