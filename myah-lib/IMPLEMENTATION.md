# Implement Myah in your client

This guide covers every feature exposed by **myah-lib**, including normal Myah login and login through
your own service. You need Java 8 and Gson 2.2.4 or newer. Minecraft 1.8.9 already provides Gson.

The library supplies data and formatting; your client supplies screens, rendering and game events.
The snippets fit into your existing client. Names such as `showStatus`, `saveSecurely`, `drawRow` and
`yourApi` are your own UI, storage, rendering and backend helpers, not library methods.

## 1. Build and include it

From the Myah repository root, with a Java 8 JDK in `JAVA_HOME`:

```bat
gradlew.bat -p myah-lib test build
```

Copy `myah-lib/build/libs/myah-lib-1.0.0.jar` to your client's `libs/`. For a Gradle/ForgeGradle 2.1 project:

```groovy
configurations { embed; compile.extendsFrom embed }
dependencies { embed files('libs/myah-lib-1.0.0.jar') }
jar { from { configurations.embed.collect { zipTree(it) } } }
```

Outside Minecraft, also supply Gson at runtime. If other mods bundle this same package, consider relocating
`dev.myah.lib` to avoid version conflicts. The library does not require the main Myah mod.

## 2. Choose the ready-made Forge adapter or your own integration

For the quickest Forge 1.8.9 integration, copy `myah-lib/forge-template/src/main/java/dev/myah/forge/`
into your client and include the library. During initialization, on the client thread:

```java
MyahForge forge = MyahForge.install("YourClientName",
    new File(configDirectory, "myah-account.properties"));
```

Import `dev.myah.forge.MyahForge` and `java.io.File`. `configDirectory` is your mod's configuration directory.
This adds `/myah` login/register/logout, `/irc`, nick/rank/star commands, an optional stats overlay, presence,
and Myah name formatting in chat, tab and name tags. For your own login screen:

```java
forge.signIn(username, password, false, status -> showStatus(status)); // false = login; true = register
forge.signOut();                                                    // call on logout, not after login
```

Those are alternative actions from your UI. The status callback runs on the game thread. Normal adapter
login saves the bearer token in its properties file in plain text; protect or replace that storage.
For partner login use `forge.usePartnerLogin(() -> yourApi.fetchMyahTicket())` instead. That clears an old
login/chat/presence and keeps the partner token in memory. Call `forge.signOut()` when your own user logs out.

Build the standalone example with `gradlew.bat -p myah-lib/forge-template build`.
See [Forge details and limits](docs/forge.md). The following sections show how to wire the core library yourself.

## 3. Create one shared client

Use imports from `dev.myah.lib.*`, `dev.myah.lib.features.*`, `java.util.*`, and the Java concurrency APIs
used below. Forge snippets also use `net.minecraft.client.Minecraft` and
`net.minecraft.client.network.NetworkPlayerInfo`.

```java
Minecraft mc = Minecraft.getMinecraft();
MyahClient myah = MyahClient.builder("YourClientName")
    .installId(savedInstallUuid)
    .build();
MyahLobby lobby = new MyahLobby(myah, mc::addScheduledTask);
```

Generate `savedInstallUuid` once with `UUID.randomUUID().toString()` and persist it. The default endpoint is
`wss://myah.novoline.lol/v1/socket`. Use your client's name; `official` is reserved.

Network work runs off the game thread. Always dispatch UI/world changes through `mc.addScheduledTask`.
Never call `.get()` or `.join()` on a network future from the render or game thread.

## 4. Implement Myah username/password login

For a login button, take values from your own username and masked password fields:

```java
myah.login(username, password).whenComplete((account, failure) -> {
    if (failure != null) {
        mc.addScheduledTask(() -> showStatus("Myah login failed"));
        return;
    }
    saveSecurely(account.token, account.username);
    mc.addScheduledTask(() -> showStatus("Signed in as " + account.username));
});
```

For registration use `myah.register(username, password)` with the same completion handler. Usernames are
3–16 letters, digits or underscores; passwords are 12–128 characters. Registration can be closed or rate limited.
Both calls sign the shared client in automatically. Never persist the password or print the returned token.
`saveSecurely` runs on a completion thread: use protected storage and keep disk work off the game thread.

On a later launch, **instead of** a fresh login:

```java
myah.useAccount(savedToken, savedUsername);
```

Restoration makes no request. `isSignedIn()` means a token is held locally, not that the server has validated it.
On a subsequent 401, clear the saved credential and return to login. Normal tokens renew during authenticated
use and expire after three years of inactivity. `Account.expiresIn` is `0` for these accounts.

## 5. Or use your service's login, without a Myah password

First have the Myah owner enroll your partner ID, client name and backend-only signing secret. Your backend
must authenticate the user with **your existing auth**, check their access, and return a fresh ticket.

```java
AutoCloseable partnerSession = myah.keepPartnerSession(
    () -> yourApi.fetchMyahTicket(),
    account -> mc.addScheduledTask(() -> showStatus("Myah: " + account.username)),
    failure -> mc.addScheduledTask(() -> showStatus("Myah sign-in unavailable")));
```

`yourApi.fetchMyahTicket()` makes an authenticated HTTPS request to your backend and returns just its ticket
string. It runs on a library thread and may block. The partner signing secret must never enter your client.
For a single exchange, use `myah.loginWithTicket(ticket)`.

The server creates a passwordless account tied to the partner's permanent user ID. It never takes over an
existing Myah account. Always use the canonical username returned by Myah; collisions receive a suffix.
Partner tokens last 12 hours (`expiresIn == 43200`), with automatic renewal by obtaining another ticket.
Each ticket works once. Retry with a fresh ticket, never the consumed one.

`myah.signOut()` cancels renewal and clears local auth. Closing `partnerSession` only stops renewal and
leaves the current token in place. Replacing an account also cancels the old managed partner session.
Partner registration is required even when the endpoint is already deployed.

See [backend setup, ticket format, and Node/Python/Java examples](docs/partner-login.md).

## 6. Publish presence, nick, rank, stars and cosmetics

Both login methods still require proof of the Minecraft name before publishing. Use the real session name,
and let the library perform the challenge through Minecraft's session service:

```java
MinecraftSession session = serverId -> mc.getSessionService().joinServer(
    mc.getSession().getProfile(), mc.getSession().getToken(), serverId);
// Field on your integration class, written by the game thread:
// private volatile Presence presence;
AutoCloseable keeping = myah.keepPresence(() -> presence, session,
    failure -> mc.addScheduledTask(() -> showStatus("Presence unavailable")));
```

On your game tick, while connected and signed in, replace the `presence` field with a fresh value:

```java
Presence next = lobby.self().applyTo(Presence.of(mc.thePlayer.getName()).server(serverAddress));
// Optional cosmetic identifiers, if your renderer supports them:
next.cape("2wxa6iqb").wings("AABBCC");
presence = next;
```

Build the entire value before assigning the volatile field if you add cosmetics; do not mutate it after
publication. `serverAddress` is the current server address. The supplier must only read your snapshot,
not the live world. Presence refreshes on changes and every 45 seconds; entries expire after two minutes.
The Minecraft session token goes to Mojang only. Outside Minecraft, use
`MinecraftSession.mojang(() -> accessToken, profileUuid)`.

Set local display options on the game thread:

```java
lobby.self().setNick("Ghost");       // "off" resets
lobby.self().setRank("YOUTUBE");     // "off" resets; "none" hides locally
lobby.self().setStars(500);          // 0 resets
String shown = lobby.display(originalText);
```

Run chat/tab/name-tag/sidebar text through `display` in your renderer. Persist `nick()`, `rank()` and
`stars()` yourself. Publishing `applyTo(...)` shares these values with other Myah clients; hiding a rank
with `none` is local only. Cosmetics are metadata: your client must implement their rendering.

## 7. Find Myah users and add friends

```java
myah.lookup(namesInTabList).thenAccept(users -> mc.addScheduledTask(() -> {
    String shown = MyahFormat.apply(originalText, users, true);
    // Use shown in your renderer; users are keyed by lower-case Minecraft name.
}));
myah.addFriend("TheirMyahUsername");
myah.friends().thenAccept(friends -> mc.addScheduledTask(() -> showFriends(friends)));
myah.friendsOn("mc.hypixel.net").thenAccept(friends -> mc.addScheduledTask(() -> showFriends(friends)));
```

Both auth methods work. Friend lists are one-way and use Myah usernames. Avoid polling faster than every
few seconds. `MyahLobby` can manage the nearby-user lookup for you.

## 8. Connect IRC

```java
AutoCloseable chat = myah.subscribeChat(
    message -> mc.addScheduledTask(() -> showChat(message.username, MyahFormat.strip(message.message))),
    failure -> mc.addScheduledTask(() -> showStatus("Myah chat disconnected")));
myah.sendChat("Hello from our client");
```

Messages are 1–256 characters. Strip formatting/newlines as appropriate for your UI. Subscriptions reconnect
with backoff and catch up; 401 ends a subscription. Close it on logout, and create a new one after successful
login. Send failures are not retried automatically. Handle their futures to show a useful error.

## 9. Add stats, player profiles and an overlay

Stats work for guests too; no Hypixel API key belongs in your client for these relayed requests:

```java
myah.uuid("SomePlayer").thenCompose(myah::playerStats).thenAccept(stats ->
    mc.addScheduledTask(() -> showProfile(stats)));
myah.stats(playerUuid).thenAccept(stats -> mc.addScheduledTask(() -> showBedWars(stats)));
```

`PlayerStats` contains BedWars, Duels, SkyWars, rank, network level, socials, tags and the raw response.
`BedWarsStats` exposes stars, kills, finals, wins and ratios. Check `found`; hidden winstreaks are `-1`.

For a cached overlay, update `MyahLobby` a few times per second on the game thread:

```java
List<MyahLobby.Entry> entries = new ArrayList<>();
for (NetworkPlayerInfo info : mc.getNetHandler().getPlayerInfoMap()) {
    UUID id = info.getGameProfile().getId();
    if (id != null && id.version() != 2) {
        entries.add(new MyahLobby.Entry(id, info.getGameProfile().getName()));
    }
}
lobby.update(mc.thePlayer.getName(), entries);
List<PlayerView> rows = lobby.players();
rows.sort(Column.FKDR.order());
for (PlayerView row : rows) {
    drawRow(Column.NAME.text(row), Column.STARS.text(row), Column.FKDR.text(row), Column.TAGS.text(row));
}
```

Guard player/world/network-handler access when disconnected. Use `PlayerView.state` for loading, missing,
failed or skipped data. `NICKED` means stats were not found and is not proof of a nickname.
Other columns include KDR, WLR, finals, wins, winstreak, network level and Myah username.
See [overlay settings and rendering](docs/overlay.md).

## 10. Add warnings and player tags

```java
lobby.urchin = true;                                    // signed-in Urchin warnings
lobby.localTags().add(playerUuid, "Rusher", "rushed us twice");
String savedTags = lobby.localTags().toJson();           // persist in your own settings
lobby.localTags().load(savedTags);                      // restore later
lobby.localTags().remove(playerUuid);
myah.submitTag(playerUuid, "SomePlayer", "Reason for review");
myah.urchinTags(Arrays.asList("SomePlayer"));            // optional direct lookup
```

Local tags are private and held in memory until you save them. Community tags need review before appearing
in stats. Urchin and community submissions require sign-in. Draw `PlayerView.tags`, or use the direct lookup's
future. Urchin shares a service-wide budget of 60 names per five minutes.

## 11. Wire the BedWars helpers to your events

```java
SplitDetector split = new SplitDetector();
SniperScore sniper = new SniperScore();
split.addTeammates(teammateNames);                        // exclude your own name
String mate = split.onChat(chatLine, yourName, System.currentTimeMillis());
if (mate != null) showStatus("You and " + mate + " are both down");
sniper.observe(playerUuid, "minecraft:chainmail_boots", millisSinceMatchStart);
String warning = sniper.verdict(playerUuid, otherWarningCount);
int score = sniper.rushScore(playerUuid);
String details = sniper.summary(playerUuid);
boolean fresh = SniperScore.freshAccount(fkdr, kdr, wlr, winstreak);
```

Use both helpers on the game thread. Feed actual teammate death lines and observed equipment; the library
does not hook those events itself. Split reminders exclude final kills. Reset both between matches.
Sniper scores are hints. The main mod's complete alert system is not exported by myah-lib.

## 12. Disconnect, logout, errors and shutdown

On world/server disconnect, set `presence = null`, call `myah.leave()` if signed in, and `lobby.clear()`.
On logout also close `chat`, call `myah.signOut()`, and delete the saved bearer credential. Calling `leave()`
before `signOut()` lets the asynchronous leave complete with the departing token. For partner mode,
sign-out cancels renewal too. On process shutdown, call `myah.close()` to stop its handles and executors.

Handle futures with `whenComplete` or `exceptionally`; unwrap `CompletionException` before checking
`MyahException.status()`. Show a login prompt for 401; wait before retrying 429. Never print credentials
or whole auth responses. Use HTTPS/WSS with certificate validation. A custom `sslSocketFactory` configures
Myah WebSocket and HTTPS addon traffic; Mojang UUID lookup and the standalone session helper use default JDK HTTPS.

Stats budgets are 60 unique players per 25 minutes for guests, or 350 per 10 minutes for accounts.
`MyahLobby` skips new stats and Urchin requests above 32 listed players by default. Keep its caching and
request limits when building your UI.

## Verify your integration

```bat
gradlew.bat -p myah-lib test build
gradlew.bat -p myah-lib/forge-template build
python myah-lib/tools/check_live.py
```

The Python command also needs the [server requirements](../../Myah-Server/server/requirements.txt). Keep
the backend checkout at sibling `Myah-Server/`, or set `MYAH_SERVER_ROOT` to its checkout root. It starts a disposable
loopback server, uses fixture upstream responses, and checks native/partner auth, ticket replay/forgery,
name proof, presence, friends, IRC, stats and tags. It does not validate your external auth service or
exercise rendering inside your actual Minecraft client; test those with your enrolled backend.

Detailed references: [API](docs/api.md), [Forge](docs/forge.md), [overlay](docs/overlay.md),
[partner login](docs/partner-login.md), [wire protocol](docs/protocol.md),
[server operations](../../Myah-Server/server/README.md).
