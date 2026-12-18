package dev.myah.core;

import dev.myah.alert.TrapAlertService;
import dev.myah.alert.HackerAlertService;
import dev.myah.alert.SnipeAlertService;
import dev.myah.alert.MovementAnomalyService;
import dev.myah.account.AccountStatusService;
import dev.myah.bedwars.BedWarsGameDetector;
import dev.myah.bedwars.BedWarsGameState;
import dev.myah.bedwars.GameAutomationService;
import dev.myah.api.CredentialAwareProvider;
import dev.myah.api.CredentialProviderRegistration;
import dev.myah.api.CredentialValidationResult;
import dev.myah.api.flags.PlayerFlagProvider;
import dev.myah.api.flags.UrchinFlagProvider;
import dev.myah.api.mock.MockFailure;
import dev.myah.api.mock.MockFlagProvider;
import dev.myah.api.mock.MockStatsProvider;
import dev.myah.api.mock.SwitchingFlagProvider;
import dev.myah.api.mock.SwitchingStatsProvider;
import dev.myah.api.network.HttpService;
import dev.myah.api.stats.AuroraCredentialProvider;
import dev.myah.api.stats.HypixelStatsProvider;
import dev.myah.api.stats.MyahStatsService;
import dev.myah.command.CommandMyah;
import dev.myah.command.CommandPlayer;
import dev.myah.command.CommandCmdLog;
import dev.myah.config.ConfigStore;
import dev.myah.config.AccountsStore;
import dev.myah.config.CredentialRecord;
import dev.myah.config.CredentialState;
import dev.myah.config.CredentialsStore;
import dev.myah.debug.MyahLog;

import dev.myah.debug.StatsNetworkLog;
import dev.myah.debug.DebugScenarioService;
import dev.myah.flags.LocalFlagRepository;
import dev.myah.notification.NotificationManager;
import dev.myah.notification.NotificationType;
import dev.myah.player.PlayerTracker;
import dev.myah.player.PlayerDisplayOverrides;
import dev.myah.player.PartyStatsService;
import dev.myah.player.UsernameResolver;
import dev.myah.party.PartyUtilsService;
import dev.myah.render.font.FontManager;
import dev.myah.ui.ClientEvents;
import dev.myah.user.UserService;
import dev.myah.media.MusicService;
import dev.myah.cosmetic.CosmeticsService;
import dev.myah.cosmetic.CosmeticsRenderer;
import dev.myah.update.UpdateService;
import dev.myah.discord.DiscordRpcService;
import dev.myah.user.PartyAutomationService;
import java.io.File;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiConsumer;
import net.minecraft.command.ICommand;
import net.minecraftforge.fml.common.eventhandler.EventBus;
import net.minecraftforge.client.ClientCommandHandler;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.FMLCommonHandler;

public final class MyahCore {
    private static volatile MyahCore instance;
    private final TaskExecutor executor = new TaskExecutor();
    private final ConfigStore config;
    private final AccountsStore accounts;
    private final CredentialsStore credentials;
    private final LocalFlagRepository flags;
    private final FontManager fonts;
    private final HttpService http = new HttpService(executor);
    private final NotificationManager notifications;
    private final AccountStatusService accountStatus;
    private final ConnectionAlertService connectionAlerts;
    private final FreelookService freelook;
    private final HitRegService hitReg;
    private final GameAutomationService automation;
    private final MyahStatsService myahStats;
    private final HypixelStatsProvider hypixel;
    private final AuroraCredentialProvider aurora;
    private final LocalDisplayFaker displayFaker;
    private final PlayerDisplayOverrides displayOverrides;
    private final UrchinFlagProvider urchin;
    private final MockStatsProvider mockStats = new MockStatsProvider();
    private final MockFlagProvider mockFlags = new MockFlagProvider();
    private final PlayerTracker players;
    private final UsernameResolver usernameResolver;
    private final PartyStatsService partyStats;
    private final TrapAlertService traps;
    private final HackerAlertService hackerAlerts;
    private final SnipeAlertService snipeAlerts;
    private final dev.myah.player.SessionStats sessionStats = new dev.myah.player.SessionStats();
    private final dev.myah.alert.EquipmentGameCheck equipmentGame = new dev.myah.alert.EquipmentGameCheck();
    private final dev.myah.bedwars.BedTrackerService bedTracker = new dev.myah.bedwars.BedTrackerService();
    private final dev.myah.alert.ItemAlertService itemAlerts;
    private final dev.myah.player.TeamService teams;
    private final dev.myah.alert.ArmorAlertService armorAlerts;
    private final dev.myah.alert.AlertPartyNotifier alertParty;
    private final dev.myah.config.AnticheatMemoryStore anticheatHistory;
    private final dev.myah.alert.AnticheatMemoryService anticheatMemory;
    private final WorldChangerService worldChanger;
    private final MovementAnomalyService anticheat;
    private final dev.myah.alert.FastMineCheck fastMine;
    private final dev.myah.alert.AimCheck aim;
    private final dev.myah.alert.PlayerCheckService playerChecks;
    private final dev.myah.alert.PortedAntiCheatService observerChecks;
    private final PreventCrashService preventCrash;
    private final BedWarsGameDetector games;
    private final DebugScenarioService debugScenarios;
    private final UserService users;
    private final MusicService music;
    private final CosmeticsService cosmetics;
    private final UpdateService updates;
    private final DiscordRpcService discord;
    private final PartyAutomationService partyAutomation;
    private final PartyUtilsService partyUtils;
    private final List<CredentialProviderRegistration> credentialProviders;

    private MyahCore(File minecraftConfigDirectory) {
        dev.myah.api.network.TlsPolicy.install();
        config = new ConfigStore(minecraftConfigDirectory, executor); config.load();
        fonts = new FontManager(minecraftConfigDirectory, executor, config.get());
        setMockFailure(config.get().developer.mockFailure);
        accounts = new AccountsStore(minecraftConfigDirectory, executor); accounts.load();
        credentials = new CredentialsStore(minecraftConfigDirectory, executor); credentials.load();
        users = new UserService(executor, credentials, config.get());
        flags = new LocalFlagRepository(minecraftConfigDirectory, executor); flags.load();
        notifications = new NotificationManager(config.get());
        accountStatus = new AccountStatusService(accounts, executor, config.get());
        connectionAlerts = new ConnectionAlertService(config.get());
        freelook = new FreelookService(config.get());
        hitReg = new HitRegService(config.get());
        automation = new GameAutomationService(config.get(), executor);
        myahStats = new MyahStatsService(http, users, config.get());
        hypixel = new HypixelStatsProvider(http, credentials, config.get(), executor, myahStats, sessionStats);
        aurora = new AuroraCredentialProvider(credentials);
        displayFaker = new LocalDisplayFaker(config.get(), hypixel);
        displayOverrides = new PlayerDisplayOverrides();
        urchin = new UrchinFlagProvider(http, credentials, myahStats, config.get(), executor.scheduler());
        credentialProviders = Collections.unmodifiableList(Arrays.asList(
            new CredentialProviderRegistration("hypixel", "Hypixel", hypixel,
                () -> hypixel.isEnabled(),
                value -> config.get().providers.hypixelEnabled = value),
            new CredentialProviderRegistration("aurora", "Aurora", aurora,
                () -> config.get().providers.auroraKeyEnabled,
                value -> config.get().providers.auroraKeyEnabled = value),
            new CredentialProviderRegistration("urchin", "Urchin", urchin,
                () -> config.get().providers.urchinEnabled,
                value -> config.get().providers.urchinEnabled = value)
        ));
        usernameResolver = new UsernameResolver(http);
        hackerAlerts = new HackerAlertService(config.get(), notifications);
        snipeAlerts = new SnipeAlertService(config.get(), notifications, http);
        alertParty = new dev.myah.alert.AlertPartyNotifier(config.get());
        anticheatHistory = new dev.myah.config.AnticheatMemoryStore(minecraftConfigDirectory, executor);
        executor.scheduler().execute(anticheatHistory::load);
        anticheatMemory = new dev.myah.alert.AnticheatMemoryService(config.get(), anticheatHistory);
        worldChanger = new WorldChangerService(config.get());
        teams = new dev.myah.player.TeamService(config.get(),
            () -> MyahCore.get().games() != null && MyahCore.get().games().getState() == dev.myah.bedwars.BedWarsGameState.IN_GAME);
        itemAlerts = new dev.myah.alert.ItemAlertService(config.get(), notifications, alertParty::enqueue);
        itemAlerts.ignore(teams);
        armorAlerts = new dev.myah.alert.ArmorAlertService(config.get(), notifications, alertParty::enqueue);
        armorAlerts.ignore(teams);
        anticheat = new MovementAnomalyService(config.get(), notifications, anticheatMemory, alertParty::enqueue);
        anticheat.ignore(teams);
        fastMine = new dev.myah.alert.FastMineCheck(config.get(), anticheat);
        aim = new dev.myah.alert.AimCheck(config.get(), anticheat);
        playerChecks = new dev.myah.alert.PlayerCheckService(config.get(), anticheat);
        observerChecks = new dev.myah.alert.PortedAntiCheatService(config.get(), anticheat,
            name -> MyahCore.get().partyAutomation().isFriend(name));
        preventCrash = new PreventCrashService(config.get(), fastMine, worldChanger, aim, playerChecks, observerChecks, connectionAlerts::onPacket);
        players = new PlayerTracker(new SwitchingStatsProvider(hypixel, mockStats, config.get()), Arrays.<PlayerFlagProvider>asList(new SwitchingFlagProvider(urchin, mockFlags, config.get())), flags, usernameResolver, hackerAlerts, hypixel);
        partyStats = new PartyStatsService(hypixel, usernameResolver, config.get(), executor);
        traps = new TrapAlertService(config.get(), automation);
        games = new BedWarsGameDetector(new BedWarsGameDetector.Listener() {
            @Override public void onStateChanged(BedWarsGameState previous, BedWarsGameState current, String source) {
                if (!source.startsWith("developer-")) sessionStats.onGameState(current);
                automation.onStateChanged(previous, current);
                if (current == BedWarsGameState.IN_GAME && previous != BedWarsGameState.IN_GAME) {
                    players.beginGame();
                    displayOverrides.clear();
                } else if (previous == BedWarsGameState.IN_GAME && current != BedWarsGameState.IN_GAME) {
                    players.endGameRoster();
                    displayOverrides.clear();
                }
            }
        });
        debugScenarios = new DebugScenarioService(players, notifications, games);
        music = new MusicService(config.get(), executor);
        cosmetics = new CosmeticsService(minecraftConfigDirectory, config.get(), executor, config);
        updates = new UpdateService(config.get(), http, notifications, executor, minecraftConfigDirectory);
        discord = new DiscordRpcService(config.get(), executor, notifications);
        partyAutomation = new PartyAutomationService(config.get(), users);
        partyUtils = new PartyUtilsService(config.get(), partyStats);
    }

    public static synchronized void create(File configDirectory) {
        if (instance != null) return;
        instance = new MyahCore(configDirectory);
        Runtime.getRuntime().addShutdownHook(new Thread(new Runnable() {
            @Override public void run() {
                MyahCore current = instance;
                if (current != null) current.shutdown();
            }
        }, "myah-shutdown"));
    }
    public static MyahCore get() { if (instance == null) throw new IllegalStateException("myah core is not initialized"); return instance; }
    public static boolean isAvailable() { return instance != null; }
    public dev.myah.player.SessionStats sessionStats() { return sessionStats; }
    public dev.myah.alert.EquipmentGameCheck equipmentGame() { return equipmentGame; }
    public dev.myah.bedwars.BedTrackerService bedTracker() { return bedTracker; }
    public dev.myah.alert.ItemAlertService itemAlerts() { return itemAlerts; }
    public dev.myah.player.TeamService teams() { return teams; }
    public dev.myah.alert.ArmorAlertService armorAlerts() { return armorAlerts; }
    public dev.myah.alert.AlertPartyNotifier alertParty() { return alertParty; }
    public dev.myah.config.AnticheatMemoryStore anticheatHistory() { return anticheatHistory; }
    public dev.myah.alert.AnticheatMemoryService anticheatMemory() { return anticheatMemory; }
    public WorldChangerService worldChanger() { return worldChanger; }
    public dev.myah.alert.FastMineCheck fastMine() { return fastMine; }
    public dev.myah.alert.AimCheck aim() { return aim; }
    public dev.myah.alert.PlayerCheckService playerChecks() { return playerChecks; }
    public dev.myah.alert.PortedAntiCheatService observerChecks() { return observerChecks; }
    public void initialize() {
        initialize(EventBus::register);
    }

    void initialize(BiConsumer<EventBus, Object> events) {
        // One shared instance: on native Forge both "buses" are the same object, so two instances ran every
        // handler twice. The repeat registration is ignored there; Lunar's two buses are separate.
        ClientEvents clientEvents = new ClientEvents();
        events.accept(MinecraftForge.EVENT_BUS, clientEvents);
        events.accept(FMLCommonHandler.instance().bus(), clientEvents);
        dev.myah.render.OldAnimations animations = new dev.myah.render.OldAnimations();
        events.accept(FMLCommonHandler.instance().bus(), animations);
        // Performance hooks are blocked on OneClient (its own renderer and Forge Compat layer).
        if (!ClientIdentity.isOneClient()) {
            dev.myah.performance.PerformanceEvents performance = new dev.myah.performance.PerformanceEvents(config.get());
            events.accept(MinecraftForge.EVENT_BUS, performance);
            events.accept(FMLCommonHandler.instance().bus(), performance);
        }
        register(new CommandMyah());
        register(new CommandPlayer());
        register(new CommandCmdLog());
        register(new dev.myah.command.CommandShoutMessage());
        register(new dev.myah.command.CommandOnline());
        register(new dev.myah.command.CommandPartyShortcut("pt", "transfer"));
        register(new dev.myah.command.CommandPartyShortcut("pk", "kick"));
        register(new dev.myah.command.CommandPartyShortcut("pp", "promote"));
        for (String alias : Arrays.asList("stats", "ref", "bind", "4v", "3v", "2v", "1v")) {
            register(new CommandMyah(alias));
        }
        accountStatus.checkCurrent();
        MyahLog.info("myah initialized");
    }

    private static void register(ICommand command) {
        ClientCommandHandler.instance.registerCommand(command);
    }

    public void postInitialize() {
        postInitialize(EventBus::register);
    }

    void postInitialize(BiConsumer<EventBus, Object> events) {
        events.accept(MinecraftForge.EVENT_BUS, new CosmeticsRenderer(cosmetics, config.get()));
        validateScheduledCredentials();
        users.resumeSignIn();
        updates.check();
    }
    public void shutdown() { StatsNetworkLog.setEnabled(false); users.close(); freelook.reset(); discord.clear(); config.saveNow(); anticheatHistory.saveNow(); executor.shutdown(); }
    public ConfigStore config(){return config;} public AccountsStore accounts(){return accounts;} public CredentialsStore credentials(){return credentials;} public LocalFlagRepository flags(){return flags;} public FontManager fonts(){return fonts;} public NotificationManager notifications(){return notifications;} public AccountStatusService accountStatus(){return accountStatus;} public ConnectionAlertService connectionAlerts(){return connectionAlerts;} public FreelookService freelook(){return freelook;} public HitRegService hitReg(){return hitReg;} public MyahStatsService myahStats(){return myahStats;} public HypixelStatsProvider hypixel(){return hypixel;} public LocalDisplayFaker displayFaker(){return displayFaker;} public PlayerDisplayOverrides displayOverrides(){return displayOverrides;} public UrchinFlagProvider urchin(){return urchin;} public PlayerTracker players(){return players;} public UsernameResolver usernameResolver(){return usernameResolver;} public PartyStatsService partyStats(){return partyStats;} public TrapAlertService traps(){return traps;} public HackerAlertService hackerAlerts(){return hackerAlerts;} public SnipeAlertService snipeAlerts(){return snipeAlerts;} public MovementAnomalyService anticheat(){return anticheat;} public PreventCrashService preventCrash(){return preventCrash;} public BedWarsGameDetector games(){return games;} public DebugScenarioService debugScenarios(){return debugScenarios;} public UserService users(){return users;} public TaskExecutor executor(){return executor;} public HttpService http(){return http;} public List<CredentialProviderRegistration> credentialProviders(){if(config.get().providers.urchinUseOwnKey)return credentialProviders;List<CredentialProviderRegistration> visible=new java.util.ArrayList<CredentialProviderRegistration>();for(CredentialProviderRegistration registration:credentialProviders)if(!"urchin".equals(registration.getId()))visible.add(registration);return Collections.unmodifiableList(visible);}
    public MusicService music(){return music;}
    public CosmeticsService cosmetics(){return cosmetics;}
    public UpdateService updates(){return updates;}
    public DiscordRpcService discord(){return discord;}
    public PartyAutomationService partyAutomation(){return partyAutomation;}
    public PartyUtilsService partyUtils(){return partyUtils;}
    private dev.myah.bedwars.SplitReminder splitReminder;
    public synchronized dev.myah.bedwars.SplitReminder splitReminder() {
        if (splitReminder == null) splitReminder = new dev.myah.bedwars.SplitReminder(config.get());
        return splitReminder;
    }

    public CompletableFuture<String> validateConfiguredCredentials() {
        List<CompletableFuture<CredentialValidationResult>> futures = new java.util.ArrayList<CompletableFuture<CredentialValidationResult>>();
        for (CredentialProviderRegistration registration : credentialProviders) {
            if (!registration.isEnabled()) continue;
            if ("urchin".equals(registration.getId()) && !config.get().providers.urchinUseOwnKey) continue;
            CredentialAwareProvider provider = registration.getProvider();
            String id = registration.getId();
            CredentialRecord before = credentials.get(id);
            if (!before.isConfigured()) continue;
            futures.add(provider.validateCredentials().thenApply(result -> { CredentialState previous=credentials.get(id).lastValidationResult; credentials.setValidation(id,result.getState()); if ((result.getState()==CredentialState.INVALID||result.getState()==CredentialState.UNAUTHORIZED)&&previous==CredentialState.VALID) notifications.show(registration.getDisplayName()+" API","Your API credential is no longer valid. Data is temporarily unavailable.",NotificationType.WARNING,"credential-"+id); return result; }));
        }
        if(futures.isEmpty())return CompletableFuture.completedFuture("No configured credentials");
        return CompletableFuture.allOf(futures.toArray(new CompletableFuture[0])).thenApply(ignored -> "Credential validation finished");
    }

    private void validateScheduledCredentials(){if(hypixel.isEnabled()&&credentials.needsValidation("hypixel",86400000L)||config.get().providers.urchinEnabled&&config.get().providers.urchinUseOwnKey&&credentials.needsValidation("urchin",86400000L))validateConfiguredCredentials();}
    public void debugNotifications(){notifications.show("Info","A compact informational notification",NotificationType.INFO);notifications.show("Warning","A warning stays monochrome",NotificationType.WARNING);notifications.show("Long notification","This verifies wrapping and stacked notification placement at the current GUI scale.",NotificationType.ERROR);}
    public void setMockFailure(String name){MockFailure f;try{f=MockFailure.valueOf(name);}catch(Exception ignored){f=MockFailure.SUCCESS;}mockStats.setFailure(f);mockFlags.setFailure(f);config.get().developer.mockFailure=f.name();}
    public void enableMockMode(){config.get().developer.debug=true;config.get().developer.mockProviders=true;setMockFailure("SUCCESS");config.saveSoon();notifications.show("Mock providers enabled","Using local fake player data; no API requests will be made.",NotificationType.INFO,"mock-enabled");}
    public void debugLoadMockData(){enableMockMode();debugScenarios.loadMockData();}
}
