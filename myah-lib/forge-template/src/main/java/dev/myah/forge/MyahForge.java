package dev.myah.forge;

import dev.myah.lib.Account;
import dev.myah.lib.Column;
import dev.myah.lib.MinecraftSession;
import dev.myah.lib.MyahClient;
import dev.myah.lib.MyahLobby;
import dev.myah.lib.MyahFormat;
import dev.myah.lib.MyahUser;
import dev.myah.lib.PlayerView;
import dev.myah.lib.Presence;
import dev.myah.lib.SelfIdentity;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletionException;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiIngame;
import net.minecraft.client.gui.GuiPlayerTabOverlay;
import net.minecraft.client.network.NetworkPlayerInfo;
import net.minecraft.command.CommandBase;
import net.minecraft.command.ICommandSender;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.ChatComponentText;
import net.minecraftforge.client.ClientCommandHandler;
import net.minecraftforge.client.event.ClientChatReceivedEvent;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

/**
 * Myah accounts, IRC, and other myah users for a Forge 1.8.9 mod. One call to {@link #install} adds:
 * {@code /myah} (sign in, register, sign out), {@code /myah nick|rank|stars|overlay},
 * {@code /irc <message>}, and myah users shown as {@code [RANK] Nick (username)} in tab, name tags, and chat.
 */
public final class MyahForge {
    /** Your own HUD: draw whatever you like from the player data. */
    public interface Overlay {
        void draw(List<PlayerView> players);
    }

    private final Minecraft mc = Minecraft.getMinecraft();
    private final MyahClient client;
    private final File file;
    private final Properties saved = new Properties();
    /** Built on the client thread, read by the library thread. */
    private volatile Presence presence;
    /** Stats, tags, myah users and your fakers for everyone listed. */
    private final MyahLobby lobby;
    private final SelfIdentity self;
    private Overlay overlay;
    private AutoCloseable chat;
    private boolean openScreen;
    private boolean tabFailed;
    private Object world;
    private int ticks;
    /** Set to false to stay invisible to other myah users while still seeing them. */
    public boolean sharePresence = true;

    private MyahForge(String clientName, File file) {
        this.file = file;
        if (file.isFile()) {
            try (InputStream input = new FileInputStream(file)) { saved.load(input); }
            catch (IOException failure) { System.out.println("Could not read " + file.getName() + ": " + failure.getMessage()); }
        }
        if (saved.getProperty("installId") == null) {
            saved.setProperty("installId", UUID.randomUUID().toString());
            save();
        }
        client = MyahClient.builder(clientName).installId(saved.getProperty("installId")).build();
        client.useAccount(saved.getProperty("token", ""), saved.getProperty("username", ""));
        lobby = new MyahLobby(client, mc::addScheduledTask);
        self = lobby.self();
        self.setNick(saved.getProperty("nick", ""));
        self.setRank(saved.getProperty("rank", ""));
        self.setStars(saved.getProperty("stars", ""));
        lobby.localTags().load(saved.getProperty("tags", ""));
        lobby.onChange(this::refreshNames);
        if (Boolean.parseBoolean(saved.getProperty("overlay", "false"))) overlay = this::drawTable;
    }

    /**
     * Call once during mod initialisation.
     *
     * @param clientName your client's name, shown to the service as the account's "client"
     * @param file where the sign-in token is kept; treat it as private
     */
    public static MyahForge install(String clientName, File file) {
        MyahForge forge = new MyahForge(clientName, file);
        // Forge 1.8.9 has a single event bus for ticks, chat and rendering.
        MinecraftForge.EVENT_BUS.register(forge);
        ClientCommandHandler.instance.registerCommand(forge.new Command("myah"));
        ClientCommandHandler.instance.registerCommand(forge.new Command("irc"));
        MinecraftSession session = serverId -> forge.mc.getSessionService()
            .joinServer(forge.mc.getSession().getProfile(), forge.mc.getSession().getToken(), serverId);
        forge.client.keepPresence(() -> forge.presence, session,
            failure -> System.out.println("myah presence: " + failure.getMessage()));
        if (forge.client.isSignedIn()) forge.startChat();
        return forge;
    }

    public MyahClient client() { return client; }
    /** Myah users currently around you, keyed by lower-case Minecraft name. */
    public Map<String, MyahUser> users() { return lobby.myahUsers(); }
    /** Everything about the listed players, plus your fakers, local tags and settings. */
    public MyahLobby lobby() { return lobby; }
    /** Replaces the built-in table with your own drawing; null draws nothing. */
    public void setOverlay(Overlay custom) { overlay = custom; }

    /** Your nick hider, rank faker and star faker; call {@link #identityChanged} after changing them yourself. */
    public SelfIdentity identity() { return self; }

    /** Saves the settings and redraws your name tag. Other users see the change within a few seconds. */
    public void identityChanged() {
        saved.setProperty("nick", self.nick());
        saved.setProperty("rank", self.rank());
        saved.setProperty("stars", Integer.toString(self.stars()));
        save();
        if (mc.thePlayer != null) mc.thePlayer.refreshDisplayName();
    }

    private void setIdentity(String[] args) {
        if (args.length == 1 && "overlay".equalsIgnoreCase(args[0])) {
            overlay = overlay == null ? this::drawTable : null;
            saved.setProperty("overlay", Boolean.toString(overlay != null));
            save();
            print("Stats overlay " + (overlay == null ? "off" : "on"));
            return;
        }
        String what = args.length == 2 ? args[0].toLowerCase(Locale.ROOT) : "";
        boolean changed = "nick".equals(what) && self.setNick(args[1]) || "rank".equals(what) && self.setRank(args[1])
            || "stars".equals(what) && self.setStars(args[1]);
        if (!changed) {
            print("/myah nick <name|off>  -  /myah rank <rank|none|off>  -  /myah stars <1-1000|off>  -  /myah overlay");
            return;
        }
        identityChanged();
        String value = "nick".equals(what) ? self.nick() : "rank".equals(what) ? self.rank()
            : self.stars() == 0 ? "" : Integer.toString(self.stars());
        print(what + (value.isEmpty() ? " off" : " set to " + value));
    }

    /** The built-in overlay, as an example of reading {@link PlayerView} through {@link Column}. */
    private void drawTable(List<PlayerView> players) {
        if (players.size() > lobby.maxStatsPlayers) return;
        Column[] columns = {Column.NAME, Column.STARS, Column.FKDR, Column.WLR, Column.WINSTREAK, Column.TAGS};
        players.sort(Column.FKDR.order());
        int x = 4;
        for (Column column : columns) {
            int width = mc.fontRendererObj.getStringWidth(column.header);
            for (PlayerView player : players) width = Math.max(width, mc.fontRendererObj.getStringWidth(column.text(player)));
            mc.fontRendererObj.drawStringWithShadow(column.header, x, 4, 0xAAAAAA);
            int y = 15;
            for (PlayerView player : players) {
                mc.fontRendererObj.drawStringWithShadow(column.text(player), x, y, column.color(player));
                y += 10;
            }
            x += width + 8;
        }
    }

    @SubscribeEvent
    public void onRenderOverlay(RenderGameOverlayEvent.Post event) {
        if (overlay == null || event.type != RenderGameOverlayEvent.ElementType.ALL || mc.gameSettings.showDebugInfo) return;
        List<PlayerView> players = lobby.players();
        if (!players.isEmpty()) overlay.draw(players);
    }

    private void refreshNames() {
        if (mc.theWorld != null) for (EntityPlayer player : mc.theWorld.playerEntities) player.refreshDisplayName();
    }

    /** Your own identity for your name, a myah user's published one for theirs. */
    private String shownName(String text, String minecraftName) {
        if (mc.thePlayer != null && minecraftName.equalsIgnoreCase(mc.thePlayer.getName())) return self.apply(text, minecraftName);
        return MyahFormat.apply(text, lobby.myahUsers().get(minecraftName.toLowerCase(Locale.ROOT)), lobby.showUsernames);
    }

    // ---- accounts --------------------------------------------------------------------------------

    /**
     * Use your client's own accounts instead of the /myah password screen: {@code ticketSource} asks your
     * backend for a signed ticket (see docs/partner-login.md). Nothing is saved to disk.
     */
    public void usePartnerLogin(Callable<String> ticketSource) {
        signOut();
        client.keepPartnerSession(ticketSource,
            account -> mc.addScheduledTask(() -> { if (client.isSignedIn() && chat == null) startChat(); }),
            failure -> System.out.println("myah sign-in: " + failure.getMessage()));
    }

    /** {@code status} receives a short result message on the client thread. */
    public void signIn(String name, String password, boolean register, Consumer<String> status) {
        (register ? client.register(name, password) : client.login(name, password))
            .whenComplete((account, failure) -> mc.addScheduledTask(() -> {
                if (failure != null) { status.accept(message(failure)); return; }
                remember(account);
                startChat();
                status.accept("Signed in as " + account.username);
            }));
    }

    public void signOut() {
        if (presence != null && client.isSignedIn()) client.leave();
        presence = null;
        stopChat();
        client.signOut();
        lobby.clear();
        saved.remove("token");
        saved.remove("username");
        save();
    }

    // ---- IRC -------------------------------------------------------------------------------------

    public void send(String text) {
        if (!client.isSignedIn()) { print("Sign in with /myah first"); return; }
        if (text.isEmpty() || text.length() > 256) { print("IRC messages are 1-256 characters"); return; }
        client.sendChat(text).whenComplete((ignored, failure) -> {
            if (failure != null) mc.addScheduledTask(() -> print("Message not sent: " + message(failure)));
        });
    }

    private void startChat() {
        stopChat();
        chat = client.subscribeChat(
            received -> mc.addScheduledTask(() -> print("§7[§f" + received.username + "§7] : §f"
                + MyahFormat.strip(received.message).replace('\n', ' '))),
            failure -> System.out.println("myah chat: " + failure.getMessage()));
    }

    private void stopChat() {
        if (chat == null) return;
        try { chat.close(); } catch (Exception ignored) { }
        chat = null;
    }

    // ---- other users -----------------------------------------------------------------------------

    @SubscribeEvent
    public void onTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        if (openScreen) {
            openScreen = false;
            mc.displayGuiScreen(new MyahLoginScreen(this));
        }
        if (world != mc.theWorld) {
            world = mc.theWorld;
            lobby.clear();
        }
        boolean online = mc.thePlayer != null && mc.getCurrentServerData() != null;
        if (!online) {
            if (presence != null && client.isSignedIn()) client.leave();
            presence = null;
            return;
        }
        presence = sharePresence
            ? self.applyTo(Presence.of(mc.thePlayer.getName()).server(mc.getCurrentServerData().serverIP)) : null;
        installTab();
        if (++ticks % 10 != 0 || mc.getNetHandler() == null) return; // twice a second; the lobby rate-limits itself
        List<MyahLobby.Entry> listed = new ArrayList<MyahLobby.Entry>();
        for (NetworkPlayerInfo info : mc.getNetHandler().getPlayerInfoMap()) {
            UUID id = info.getGameProfile().getId();
            if (id != null && id.version() != 2) listed.add(new MyahLobby.Entry(id, info.getGameProfile().getName())); // 2 = NPC
        }
        lobby.update(mc.thePlayer.getName(), listed);
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public void onChat(ClientChatReceivedEvent event) {
        if (event.type == 2 || event.message == null || mc.thePlayer == null) return;
        String original = event.message.getFormattedText();
        String shown = lobby.display(original);
        // Replacing the whole component drops click events, so only touch lines that actually change.
        if (!shown.equals(original)) event.message = new ChatComponentText(shown);
    }

    @SubscribeEvent
    public void onNameTag(PlayerEvent.NameFormat event) {
        event.displayname = shownName(event.displayname, event.entityPlayer.getName());
    }

    /** Swaps the vanilla tab list for one that shows myah identities; another mod's tab is left alone. */
    private void installTab() {
        if (tabFailed || mc.ingameGUI == null) return;
        try {
            for (Field field : GuiIngame.class.getDeclaredFields()) {
                if (field.getType() != GuiPlayerTabOverlay.class || Modifier.isStatic(field.getModifiers())) continue;
                field.setAccessible(true);
                Object current = field.get(mc.ingameGUI);
                if (current != null && current.getClass() == GuiPlayerTabOverlay.class) {
                    field.set(mc.ingameGUI, new MyahTab(mc, mc.ingameGUI));
                }
                return;
            }
            tabFailed = true;
        } catch (Exception failure) {
            tabFailed = true;
        }
    }

    // ---- plumbing --------------------------------------------------------------------------------

    private void print(String text) {
        if (mc.thePlayer != null) mc.thePlayer.addChatMessage(new ChatComponentText(text));
    }

    private static String message(Throwable failure) {
        Throwable cause = failure instanceof CompletionException && failure.getCause() != null ? failure.getCause() : failure;
        return cause.getMessage() == null ? "Request failed" : cause.getMessage();
    }

    private void remember(Account account) {
        saved.setProperty("token", account.token);
        saved.setProperty("username", account.username);
        save();
    }

    private void save() {
        try (OutputStream output = new FileOutputStream(file)) {
            saved.store(output, "myah sign-in - keep private");
        } catch (IOException failure) {
            System.out.println("Could not save " + file.getName() + ": " + failure.getMessage());
        }
    }

    private final class MyahTab extends GuiPlayerTabOverlay {
        private MyahTab(Minecraft minecraft, GuiIngame gui) { super(minecraft, gui); }

        @Override public String getPlayerName(NetworkPlayerInfo info) {
            return shownName(super.getPlayerName(info), info.getGameProfile().getName());
        }
    }

    private final class Command extends CommandBase {
        private final String name;
        private Command(String name) { this.name = name; }
        @Override public String getCommandName() { return name; }
        @Override public String getCommandUsage(ICommandSender sender) { return "irc".equals(name) ? "/irc <message>" : "/myah [nick|rank|stars <value> | overlay]"; }
        @Override public int getRequiredPermissionLevel() { return 0; }
        @Override public boolean canCommandSenderUseCommand(ICommandSender sender) { return true; }

        @Override public void processCommand(ICommandSender sender, String[] args) {
            if ("irc".equals(name)) send(String.join(" ", args).trim());
            else if (args.length > 0) setIdentity(args);
            // The chat screen closes after this returns, so open on the next tick.
            else openScreen = true;
        }
    }
}
