# myah-lib

The myah service and a few BedWars helpers as a small Java 8 library. No Minecraft or Forge dependency;
it only needs Gson, which Minecraft already ships.

## Documentation

| | |
|---|---|
| [Simple implementation guide](IMPLEMENTATION.md) | build, Myah login, partner login, and every library feature |
| [API reference](docs/api.md) | every class and method, limits and error codes |
| [Sign in with your own accounts](docs/partner-login.md) | for clients that already have a login system, with server examples |
| [Build your own overlay](docs/overlay.md) | stats, tags, name hider, rank and star faker, myah users |
| [Forge accounts, IRC and users](docs/forge.md) | a ready-made mod and a one-line adapter |
| [Wire protocol](docs/protocol.md) | for clients written in other languages |

`gradlew.bat build` also produces a Javadoc jar and a sources jar for your IDE.

## Add it to a mod

Build and publish it to your local Maven repository (run inside this folder, with a Java 8 JDK in `JAVA_HOME`):

```bat
gradlew.bat install
```

Or just copy `build/libs/myah-lib-1.0.0.jar` into your project's `libs/` folder.

In your mod's `build.gradle`, add it and pack its classes into your jar:

```groovy
repositories { mavenLocal() }
configurations { embed; compile.extendsFrom embed }
dependencies {
    embed 'dev.myah:myah-lib:1.0.0'          // or: embed files('libs/myah-lib-1.0.0.jar')
}
jar { from { configurations.embed.collect { zipTree(it) } } }
```

If two mods bundle different versions of the library, Forge loads only one of them; relocate the
`dev.myah.lib` package (for example with Shadow) if that matters to you.

## Quick start

```java
// Your client's name is required; the service records it per account.
MyahClient myah = MyahClient.builder("YourClientName").installId(savedInstallUuid).build();

// Choose one: restore a saved account OR perform a fresh login.
if (savedToken != null && !savedToken.isEmpty()) {
    myah.useAccount(savedToken, savedUsername);
} else {
    myah.login("name", "password").thenAccept(account -> saveSecurely(account.token, account.username));
}

// Tell other myah users how to show you. Kept fresh automatically.
Minecraft mc = Minecraft.getMinecraft();
MinecraftSession session = serverId ->
    mc.getSessionService().joinServer(mc.getSession().getProfile(), mc.getSession().getToken(), serverId);
// The supplier runs on a library thread: build the value in your client tick, into a volatile field.
//   presence = Presence.of(mc.thePlayer.getName()).rank("YOUTUBE").nick("Ghost").server(serverIp);
AutoCloseable keeping = myah.keepPresence(() -> presence, session, Throwable::printStackTrace);

// Find myah users around you and rewrite their names in chat.
myah.lookup(namesInTabList).thenAccept(users -> mc.addScheduledTask(() -> this.users = users));
String shown = MyahFormat.apply(chatLine, users, true);     // [YOUTUBE] Ghost (jamie): hi
```

The snippets use host-provided fields and helpers such as `savedInstallUuid`, `presence`, and `saveSecurely`.
Network work runs on library threads. Future callbacks may also run on the caller if already completed;
always use `mc.addScheduledTask` before touching the game. Failures are `MyahException`s with an HTTP-style `status()`.

## What is in it

| Call | Does |
|---|---|
| `register`, `login`, `useAccount`, `signOut` | myah accounts (the library saves nothing to disk) |
| `loginWithTicket`, `keepPartnerSession` | your backend's accounts, without a myah password ([setup](docs/partner-login.md)) |
| `publish`, `leave`, `keepPresence` | your nick, rank, stars, server, cosmetics; verifies your name when needed |
| `lookup` | which of these Minecraft names are myah users |
| `addFriend`, `friends`, `friendsOn` | friends |
| `sendChat`, `subscribeChat` | the public myah channel, with automatic reconnect |
| `stats` | BedWars stats, signed in or as a guest |
| `uuid`, `playerStats`, `urchinTags`, `submitTag` | player profiles, game modes and warnings |
| `MyahLobby`, `PlayerView`, `Column` | cached data and columns for your overlay |
| `SelfIdentity`, `LocalTags` | your local display identity and player tags |
| `MyahFormat` | rank and star badges, and rewriting names in formatted text |
| `features.SplitDetector` | "you and a teammate are both down, split" |
| `features.SniperScore` | rush-gear timing, sniper verdict, fresh-account check |

Call `close()` on shutdown to stop the background threads and streams.

## Notes

- Minecraft name verification sends your session token to Mojang only. Without Minecraft's session service,
  use `MinecraftSession.mojang(() -> accessToken, profileUuid)`.
- Chat messages from other users are unfiltered; strip anything your renderer should not show.
- The mod uses its own TLS policy; this library uses the JDK's. Pass `sslSocketFactory(...)` for the Myah
  WebSocket and HTTPS addon calls. Mojang name lookup and session verification use the JDK's default HTTPS configuration.
- The service applies rate limits per account and per address. Don't poll `lookup` faster than every
  couple of seconds.
- For a local server: `MyahClient.builder("YourClientName").url("ws://localhost:3712/v1/socket")`.

## Tests

From the repository root, `gradlew.bat -p myah-lib test build` runs the unit tests and builds the library.
With Java 8 and the server's Python requirements installed, `python myah-lib/tools/check_live.py` runs
the end-to-end protocol check with a disposable database and fixture upstream responses. It covers
partner login, forged tickets, accounts, presence verification, friends, IRC, stats and tags.
It finds the backend in this checkout's `server/` or the sibling `Myah-Server/`. Set `MYAH_SERVER_ROOT`
to the backend checkout root if it lives elsewhere.
