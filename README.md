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

- **Overlay & HUD** — session stats, resource count, active status effects with countdowns,
  and Atmosphere, Mellow and Tenacity overlay themes. Move and scale Status Effects from the HUD editor;
  toggle it under Game → Status Effects.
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

## Integrate Myah into another client

Start with the [simple implementation guide](myah-lib/IMPLEMENTATION.md). It covers Myah login,
partner tickets from another service's auth, presence, IRC, friends, stats, overlays, display identities,
tags and the library's BedWars helpers. [Library documentation](myah-lib/README.md) includes the API
and Forge adapter; backend operations are in the sibling [Myah-Server checkout](../Myah-Server/README.md).

The standalone library supplies a subset of the main mod's features. Partner auth requires a trusted
backend configuration; deploying the ticket endpoint alone does not authorize another client.

## Building

Requirements: JDK 8 and Gradle (or the included wrapper).

```bash
./gradlew build
```

The release jar is written to `build/libs/`.

## Running

### Signed bootstrap and launcher

Open `Myah Launcher.exe` without arguments for the dark desktop loader. It lists running supported
clients with their Minecraft version and PID; select one to load Myah. Command-line options still work.

**Install for Lunar 1.8.9** copies the verified package to `%LOCALAPPDATA%/Myah/loader`, briefly
restarts the Lunar launcher hidden, and sets the startup agent through Lunar's own profile-settings
API. It preserves other JVM flags, skips Badlion and other Minecraft versions, restores the selected
profile, and checks persistence in a second launcher process. Running games stay open. Original
profile arguments are backed up beside the installed packages. This currently supports Lunar's
default Windows installation location. The installer depends on Lunar's internal settings API;
an incompatible launcher update will fail verification rather than report success.

Use the [current bootstrap jar](https://github.com/jamielocal/Myah/releases/latest/download/myah-bootstrap-1.8.9-261213.jar) in a
Forge 1.8.9 mods folder, or download the [complete launcher ZIP](https://github.com/jamielocal/Myah/releases/latest/download/Myah.Launcher.zip)
and keep its entire extracted folder together. The bootstrap verifies the pinned ML-DSA-65
archive signature over hybrid TLS before extracting, then checks the signed file list for the
executable, Java runtime, native loader, runtime agent and both mod artifacts. It installs into
separate version folders under `%LOCALAPPDATA%/myah/versions/` and can fall back only to a verified
cached installation. Legacy unsigned installations are preserved and are not launched.
Once Forge finishes loading, the bootstrap automatically starts the verified launcher for that
Minecraft process, which loads Myah. Use a current Java 8 runtime; Java 8u51 rejects the bundled
crypto provider's signer and cannot download the launcher (Java 8u504 is verified).

Run `Myah Launcher.exe --verify` to check an app image and its installer runtime dependencies without attaching to Minecraft. Custom
`--mod` files outside the signed image require a `<mod filename>.manifest.json` sidecar signed
with the pinned release key. `--help` and `--list` remain available without a bundle. The launcher
uses local bundled files; the bootstrap performs the HTTPS downloads. Neither stores passwords
or private release keys. An existing bootstrap must be replaced once to gain these protections.

Release packaging (JDK 8 for Gradle, a separate JDK 17+ for jpackage):

```powershell
.\gradlew.bat test build -PmyahOutputDir=build/launcher-release
.\gradlew.bat -p myah-bootstrap test build
.\release\package_launcher.ps1 -JdkHome '<jdk-17-or-newer>' -SigningKey '<offline-private-key.pem>' -ReleaseDirectory build/launcher-release -NativeDirectory build/native-loader-261204-ui -OutputDirectory build/myah-launcher-release
```

The release directory must contain exactly one launcher, runtime-agent, Forge, Lunar and Badlion jar.
Packaging signs all app files, creates `Myah.Launcher.zip` and its `launcher.json` manifest, and
runs the packaged app's verification command. Use a new output directory for each package.

Load the built jar as a Forge 1.8.9 mod, or inject it into an already-running
client with the launcher:

```powershell
& '.\build\myah-launcher\Myah Launcher.exe' --client forge    # or: --client oneclient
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

### Badlion Client 1.8.9 (experimental)

Badlion runs vanilla Minecraft under its obfuscated names (`ave` is `Minecraft`) on the JDK
application class loader, with Java attachment disabled. `gradlew.bat build` therefore also produces
`myah-badlion-1.8.9-*.jar`: the plain Lunar build remapped from MCP to obfuscated names by
`src/tools/java/dev/myah/tools/NotchRemapper.java`, using ForgeGradle's `stable_22` SRG files. The jar
embeds `assets/myah/mappings/runtime-names.tsv`, which `dev.myah.compat.RuntimeMappings` uses to
translate the strings bytecode cannot carry (reflection names and bridge hook targets). Without that
table, as on Forge and Lunar, it changes nothing.

From the packaged launcher, double-click `Launch Myah in Badlion.cmd`, or run:

```powershell
& '.\Myah Launcher\Myah Launcher.exe' --client badlion            # inject, then open Myah's GUI
& '.\Myah Launcher\Myah Launcher.exe' --client badlion --probe    # inspect without loading Myah
```

Badlion is found by its `BLClient\<build>\1.8.9\BLClient.jar` classpath entry; only process IDs leave
the discovery query. Add `--pid <pid>` or `--wait <seconds>` as needed. In-game features use the
same bridge as Lunar. If Badlion's main menu is its own screen rather than `GuiMainMenu`, the
main-menu Accounts button will not appear there; the multiplayer one still does.

## Configuration

### Post-quantum update signatures

The optional signed updater accepts FIPS 204 ML-DSA-65 signatures on Java 8 and newer.
Its bundled Bouncy Castle 1.87 providers are isolated from the game's crypto libraries and are
not registered globally. This is algorithm support, not a FIPS 140 validated deployment.
New builds pin the public release key and choose the matching Forge or Lunar update feed;
update checks remain opt-in. Explicitly configured custom feeds and keys are preserved.

Generate a release signing key offline with OpenSSL 3.5 or newer:

```sh
openssl genpkey -algorithm ML-DSA-65 -out /secure/myah-release-private.pem
openssl pkey -in /secure/myah-release-private.pem -pubout -out myah-release-public.pem
python release/sign_update_manifest.py --key /secure/myah-release-private.pem --artifact "build/libs/myah-1.8.9-YYMMDD-main (beta).jar" --version "YYMMDD-main (beta)" --url https://myah.novoline.lol/v1/update/download --output release.json
```

Keep the private key outside the repository and distribute the public key through a trusted
channel. Set `updates.publicKeyPem` to that public PEM and `updates.manifestUrl` to the manifest
URL. Configure `MYAH_RELEASE_MANIFEST` and `MYAH_RELEASE_ARTIFACT` on the backend to serve the
matching files. Use `--openssl <path>` if OpenSSL is not on PATH. Old clients require an updated
mod before they can verify ML-DSA manifests. No production signing key is generated automatically.

ML-DSA manifests include `signatureAlgorithm: "ML-DSA-65"`. Signatures cover UTF-8 text:
`myah-update-manifest-v2\nML-DSA-65\n<version>\n<url>\n<sha256>\n<size>\n`.
Existing RSA manifests retain their original canonical format; there is no fallback from a
failed ML-DSA verification to RSA. Pinning an ML-DSA public key prevents RSA feed downgrades.

ML-DSA authenticates updates. Myah HTTPS and secure WebSockets use BCJSSE's TLS 1.3 hybrid
`X25519MLKEM768` preference, retaining TLS 1.2 and classical groups for compatible third-party
services. Platform certificate trust and hostname verification remain enforced. The production
nginx origin also prefers the hybrid group. TLS certificate authentication is still classical;
ML-DSA origin certificates require Cloudflare trust-store/account configuration.

Minecraft's login cryptography, WebSocket handshake hashes, password hashing and HMAC tokens
retain their protocol-specific algorithms. AES-256-GCM protects stored client account and
credential files as `accounts.json.enc` and `credentials.json.enc`. Windows DPAPI protects the
per-installation master key in `secrets.key.dpapi`; legacy JSON files migrate in the background
after successful encryption. Authentication failures lock persistence and preserve the files.
Keep the key file and its Windows profile: copying encrypted files to another profile is not
enough to recover them. Older builds cannot read the encrypted stores. On non-Windows systems,
set `MYAH_SECRET_KEY_FILE` to an owner-only file containing 32 random bytes before saving secrets.
This migration does not erase historical plaintext backups or user-provided import files.

Third-party service endpoints (user service, proxy list, Discord invite) live
in `dev.myah.config.MyahConfig`. Credentials and API keys are stored locally in
encrypted local storage by `CredentialsStore`. Keep encrypted stores, master keys, imported
account files and any old plaintext backups private and never commit them.

## Disclaimer

Use of third-party clients and mods may be restricted on some servers. You are
responsible for complying with the rules of any server you play on, as well as
the Minecraft EULA.

## License

See [LICENSE](LICENSE).
