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
