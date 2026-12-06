package dev.myah.command;

import dev.myah.core.MyahCore;
import dev.myah.debug.StatsNetworkLog;
import dev.myah.config.MyahConfig;
import dev.myah.chat.MyahChat;
import dev.myah.flags.LocalPlayerFlag;
import dev.myah.flags.UuidNormalizer;
import dev.myah.player.ResolvedPlayer;
import dev.myah.ui.screen.ComponentPlaygroundScreen;
import dev.myah.ui.screen.CosmeticsScreen;
import dev.myah.ui.screen.FriendsScreen;
import dev.myah.ui.screen.HudEditorScreen;
import dev.myah.ui.screen.ApiSetupScreen;
import dev.myah.ui.screen.ClickGuiScreens;
import dev.myah.ui.screen.PlayerFakerScreen;
import dev.myah.ui.screen.UserSetupScreen;
import dev.myah.ui.ClientEvents;
import java.util.Collections;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.command.CommandBase;
import net.minecraft.command.ICommandSender;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.client.network.NetworkPlayerInfo;
import net.minecraft.util.BlockPos;
import org.lwjgl.input.Keyboard;

/** Registered in ClientCommandHandler, so every /myah command is consumed before server chat. */
public final class CommandMyah extends CommandBase {
    private final String name;

    public CommandMyah() { this("myah"); }
    public CommandMyah(String name) { this.name = name; }

    @Override public String getCommandName() { return name; }
    @Override public String getCommandUsage(ICommandSender sender) {
        if ("stats".equals(name)) return "/stats";
        if ("ref".equals(name)) return "/ref";
        if ("bind".equals(name)) return "/bind <key>";
        return "/myah [gui|online|test <local|online>|cosmetics|faker|rank <rank>|friends|user [irc]|f <myah username>|compass <player|off>|flag|tag <player> <reason>|tags|debug|log <all|off|status>|hud]";
    }
    @Override public int getRequiredPermissionLevel() { return 0; }

    @Override
    public void processCommand(ICommandSender sender, String[] args) {
        String game = gameQueueId(name);
        if (game != null) { queue(game); return; }
        if ("stats".equals(name)) { MyahCore.get().partyStats().requestStats(); return; }
        if ("ref".equals(name)) { MyahCore.get().hypixel().clearCache(); chat("Stats cache cleared."); return; }
        if ("bind".equals(name)) { bind(args); return; }
        if (args.length == 0 || "gui".equalsIgnoreCase(args[0])) { ClickGuiScreens.open(); return; }
        if ("hud".equalsIgnoreCase(args[0])) { openScreen(new HudEditorScreen()); return; }
        if ("compass".equalsIgnoreCase(args[0])) { freeCompass(args); return; }
        if ("online".equalsIgnoreCase(args[0])) { online(); return; }
        if ("test".equalsIgnoreCase(args[0])) { testMode(args); return; }
        if ("cosmetics".equalsIgnoreCase(args[0])) { openScreen(new CosmeticsScreen(null)); return; }
        if ("faker".equalsIgnoreCase(args[0])) { openScreen(new PlayerFakerScreen()); return; }
        if ("rank".equalsIgnoreCase(args[0])) { rank(args); return; }
        if ("friends".equalsIgnoreCase(args[0])) { openScreen(new FriendsScreen(null)); return; }
        if ("f".equalsIgnoreCase(args[0])) { friend(args); return; }
        if ("user".equalsIgnoreCase(args[0]) || "users".equalsIgnoreCase(args[0])) {
            if (args.length == 2 && "irc".equalsIgnoreCase(args[1])) {
                if (!MyahCore.get().users().toggleIrc()) { chat("Sign in to a myah user account before enabling IRC."); return; }
                MyahCore.get().config().saveSoon();
                chat("Myah IRC: " + (MyahCore.get().users().isIrcEnabled() ? "ON. Type #<message> to chat." : "OFF."));
                return;
            }
            openScreen(new UserSetupScreen(Minecraft.getMinecraft().currentScreen));
            return;
        }
        if ("setup".equalsIgnoreCase(args[0])) { openScreen(new ApiSetupScreen(Minecraft.getMinecraft().currentScreen)); return; }
        if ("flag".equalsIgnoreCase(args[0])) { flag(args); return; }
        if ("tag".equalsIgnoreCase(args[0])) { tag(args); return; }
        if ("tags".equalsIgnoreCase(args[0])) { tags(args); return; }
        if ("debug".equalsIgnoreCase(args[0])) { debug(args); return; }
        if ("log".equalsIgnoreCase(args[0])) { log(args); return; }
        chat(getCommandUsage(sender));
    }

    static String gameQueueId(String command) {
        if ("4v".equals(command)) return "bedwars_four_four";
        if ("3v".equals(command)) return "bedwars_four_three";
        if ("2v".equals(command)) return "bedwars_eight_two";
        if ("1v".equals(command)) return "bedwars_eight_one";
        return null;
    }

    private static void queue(String game) {
        Minecraft minecraft = Minecraft.getMinecraft();
        if (minecraft.thePlayer != null) dev.myah.chat.LocalChatQueue.send("/play " + game, 10000L);
    }

    private void bind(String[] args) {
        if (args.length != 1) { chat("Usage: /bind <key>"); return; }
        String key = args[0].toUpperCase(java.util.Locale.ROOT);
        if (key.startsWith("KEY_")) key = key.substring(4);
        int code = Keyboard.getKeyIndex(key);
        if (code == Keyboard.KEY_NONE && !"NONE".equals(key)) { chat("Unknown key: " + args[0]); return; }
        MyahCore.get().config().get().clickGuiKey = code;
        MyahCore.get().config().saveSoon();
        chat("GUI bound to " + (code == Keyboard.KEY_NONE ? "NONE" : Keyboard.getKeyName(code)) + ".");
    }

    private void freeCompass(String[] args) {
        MyahConfig.Utilities utilities = MyahCore.get().config().get().utilities;
        if (args.length != 2) { chat("Usage: /myah compass <player|off>"); return; }
        if ("off".equalsIgnoreCase(args[1])) {
            utilities.freeCompass = false;
            MyahCore.get().config().saveSoon();
            chat("FreeCompass is off.");
            return;
        }
        Minecraft minecraft = Minecraft.getMinecraft();
        EntityPlayer target = null;
        if (minecraft.theWorld != null) for (Object value : minecraft.theWorld.playerEntities) {
            if (value instanceof EntityPlayer && args[1].equalsIgnoreCase(((EntityPlayer) value).getName())) {
                target = (EntityPlayer) value;
                break;
            }
        }
        if (target == null || target == minecraft.thePlayer) {
            chat("Choose a visible player in your current world.");
            return;
        }
        utilities.freeCompassTarget = target.getName();
        utilities.freeCompass = true;
        MyahCore.get().config().saveSoon();
        chat("FreeCompass is tracking " + target.getName() + ".");
    }

    private void flag(final String[] args) {
        if (args.length < 2) { chat("/myah flag add <player> <tag> [note] | remove <player> | info <player> | list"); return; }
        if ("list".equalsIgnoreCase(args[1])) { List<LocalPlayerFlag> flags = MyahCore.get().flags().search(""); chat("Local flags (" + flags.size() + "): " + names(flags)); return; }
        if (args.length < 3) { chat("A player name or UUID is required"); return; }
        UUID local = resolveVisibleOrUuid(args[2]);
        if (local != null) { applyFlag(args, local, nameFor(local, args[2])); return; }

        // Non-visible username resolution remains asynchronous and never blocks chat or rendering.
        chat("Resolving " + args[2] + "…");
        MyahCore.get().usernameResolver().resolve(args[2]).whenComplete((profile, failure) ->
            Minecraft.getMinecraft().addScheduledTask(() -> {
                if (failure != null) chat("Could not resolve player: " + safeMessage(failure));
                else applyFlag(args, profile.getUuid(), profile.getName());
            }));
    }

    private void friend(String[] args) {
        if (args.length != 2) { chat("Usage: /myah f <myah username>"); return; }
        MyahCore.get().users().addFriend(args[1]).whenComplete((username, failure) ->
            Minecraft.getMinecraft().addScheduledTask(() -> {
                if (failure != null) chat("Could not add friend: " + safeMessage(failure));
                else chat("Added myah friend: " + username);
            }));
    }

    private void online() {
        Minecraft minecraft = Minecraft.getMinecraft();
        if (minecraft.getNetHandler() == null) { chat("You are not connected to a server."); return; }
        List<String> names = new ArrayList<String>();
        for (NetworkPlayerInfo info : minecraft.getNetHandler().getPlayerInfoMap()) {
            if (info.getGameProfile() != null && info.getGameProfile().getName() != null) {
                names.add(info.getGameProfile().getName());
            }
        }
        if (names.isEmpty()) { chat("No online players found."); return; }
        StringBuilder shown = new StringBuilder();
        int limit = Math.min(40, names.size());
        for (int index = 0; index < limit; index++) {
            if (index > 0) shown.append(", ");
            shown.append(names.get(index));
        }
        if (names.size() > limit) shown.append(" ... +").append(names.size() - limit).append(" more");
        chat("Online (" + names.size() + "): " + shown);
    }

    private void testMode(String[] args) {
        if (args.length != 2 || !("local".equalsIgnoreCase(args[1]) || "online".equalsIgnoreCase(args[1]))) {
            chat("Usage: /myah test <local|online>");
            return;
        }
        boolean local = "local".equalsIgnoreCase(args[1]);
        MyahCore.get().users().setServiceMode(local ? "local" : "online");
        MyahCore.get().hypixel().clearCache();
        MyahCore.get().config().saveSoon();
        chat("Myah test endpoint: " + (local ? "local" : "online") + ".");
    }

    private void tag(final String[] args) {
        if (args.length < 3) { chat("Usage: /myah tag <player> <reason>"); return; }
        UUID local = resolveVisibleOrUuid(args[1]);
        if (local != null) { submitTag(local, nameFor(local, args[1]), join(args, 2)); return; }
        chat("Resolving " + args[1] + "…");
        MyahCore.get().usernameResolver().resolve(args[1]).whenComplete((profile, failure) ->
            Minecraft.getMinecraft().addScheduledTask(() -> {
                if (failure != null) chat("Could not resolve player: " + safeMessage(failure));
                else submitTag(profile.getUuid(), profile.getName(), join(args, 2));
            }));
    }

    private void submitTag(UUID uuid, String username, String reason) {
        MyahCore.get().myahStats().submitTag(uuid, username, reason).whenComplete((message, failure) ->
            Minecraft.getMinecraft().addScheduledTask(() -> chat(failure == null ? message : "Could not submit tag: " + safeMessage(failure))));
    }

    private void tags(String[] args) {
        if (args.length == 1) {
            MyahCore.get().myahStats().pendingTags().whenComplete((requests, failure) ->
                Minecraft.getMinecraft().addScheduledTask(() -> {
                    if (failure != null) { chat("Could not list tags: " + safeMessage(failure)); return; }
                    if (requests.isEmpty()) { chat("No tags are waiting for review."); return; }
                    chat("Pending tags (use /myah tags approve|deny <id>):");
                    for (String request : requests) chat(request);
                }));
            return;
        }
        if (args.length != 3 || !("approve".equalsIgnoreCase(args[1]) || "deny".equalsIgnoreCase(args[1]))) {
            chat("Usage: /myah tags [approve|deny <id>]");
            return;
        }
        try {
            int id = Integer.parseInt(args[2]);
            MyahCore.get().myahStats().reviewTag(id, "approve".equalsIgnoreCase(args[1])).whenComplete((message, failure) ->
                Minecraft.getMinecraft().addScheduledTask(() -> chat(failure == null ? message : "Could not review tag: " + safeMessage(failure))));
        } catch (NumberFormatException ignored) { chat("Tag ID must be a number."); }
    }

    private void rank(String[] args) {
        if (args.length != 2 || !MyahConfig.validCustomRank(args[1])) {
            chat("Usage: /myah rank <1-16 letters, numbers, +, _, ->");
            return;
        }
        MyahConfig.Fakers fakers = MyahCore.get().config().get().fakers;
        fakers.customRank = args[1];
        fakers.fakeRank = MyahConfig.FAKE_RANK_CUSTOM;
        fakers.rankFaker = true;
        MyahCore.get().config().saveSoon();
        chat("RankFaker set to [" + fakers.customRank + "].");
    }

    private void applyFlag(String[] args, UUID uuid, String name) {
        String action = args[1].toLowerCase(java.util.Locale.ROOT);
        if ("remove".equals(action)) { chat(MyahCore.get().flags().remove(uuid) ? "Flag removed." : "No local flag for that player."); return; }
        if ("info".equals(action)) { LocalPlayerFlag flag = MyahCore.get().flags().get(uuid); chat(flag == null ? "No local flag." : flag.lastKnownName + " • " + flag.tag + (flag.note.isEmpty() ? "" : " • " + flag.note)); return; }
        if ("add".equals(action)) {
            if (args.length < 4) { chat("Usage: /myah flag add <player> <tag> [note]"); return; }
            MyahCore.get().flags().upsert(uuid, name, args[3], args.length > 4 ? join(args, 4) : "");
            chat("Flag saved for " + name + ".");
            return;
        }
        chat("Unknown flag action");
    }

    private void log(String[] args) {
        if (args.length != 2) { chat("Usage: /myah log <all|off|status>"); return; }
        if ("all".equalsIgnoreCase(args[1])) {
            StatsNetworkLog.setEnabled(true);
            chat("Stats network logging ON for this session. See logs/latest.log ([STATS HTTP]). Stop with /myah log off.");
        } else if ("off".equalsIgnoreCase(args[1])) {
            StatsNetworkLog.setEnabled(false);
            chat("Stats network logging OFF. ");
        } else if ("status".equalsIgnoreCase(args[1])) {
            chat("Stats network logging: " + (StatsNetworkLog.isEnabled() ? "ON" : "OFF") + ". Output: logs/latest.log ([STATS HTTP]).");
        } else {
            chat("Usage: /myah log <all|off|status>");
        }
    }

    private void debug(String[] args) {
        MyahCore core = MyahCore.get();
        if (args.length < 2) { core.config().get().developer.debug = !core.config().get().developer.debug; core.config().saveSoon(); chat("Debug mode: " + core.config().get().developer.debug); return; }
        String action = args[1].toLowerCase(java.util.Locale.ROOT);
        if ("overlay".equals(action)) { core.config().get().developer.debugHud = !core.config().get().developer.debugHud; core.config().saveSoon(); chat("Debug HUD: " + core.config().get().developer.debugHud); return; }
        if ("gui".equals(action)) { openScreen(new ComponentPlaygroundScreen()); return; }
        if ("providers".equals(action)) { chat("Hypixel: " + core.hypixel().getStatus() + " | Urchin: " + core.urchin().getStatus()); return; }
        if ("cache".equals(action)) { core.hypixel().clearCache(); core.urchin().clearCache(); chat("Provider caches cleared."); return; }
        if ("trap".equals(action)) { core.traps().test(); return; }
        if ("notifications".equals(action)) { core.debugNotifications(); return; }
        if ("fakewarn".equals(action) || "fakeuuidflag".equals(action)) {
            core.debugScenarios().fakeUuidFlag();
            chat("Simulated local UUID warning added. flags.json was not changed.");
            return;
        }
        if ("urchin".equals(action) || "fakeurchinflagwarning".equals(action)) {
            core.debugScenarios().fakeUrchinWarning();
            chat("Simulated Urchin warning added. No provider request was made.");
            return;
        }
        if ("mockdataui".equals(action)) {
            core.debugLoadMockData();
            chat("Local mock data loaded into the overlay.");
            return;
        }
        if ("gamestart".equals(action)) {
            core.debugScenarios().forceGameStart();
            chat("BedWars game-start mode forced for this session.");
            return;
        }
        if ("ult".equals(action)) {
            boolean enabled = core.debugScenarios().toggleUltPacketDebug();
            chat("Ult S38 lobby inspector: " + (enabled ? "ON (details print to console)" : "OFF") + ".");
            return;
        }
        if ("mock".equals(action) && args.length > 2) { core.config().get().developer.debug = true; core.config().get().developer.mockProviders = true; core.setMockFailure(args[2].toUpperCase(java.util.Locale.ROOT)); core.config().saveSoon(); chat("Mock failure set to " + args[2].toUpperCase(java.util.Locale.ROOT)); return; }
        chat("/myah debug [overlay|gui|providers|cache|trap|notifications|fakewarn|urchin|mockdataui|gamestart|ult|mock <state>]");
    }

    private static UUID resolveVisibleOrUuid(String value) {
        try { return UuidNormalizer.parse(value); } catch (Exception ignored) { }
        Minecraft minecraft = Minecraft.getMinecraft();
        if (minecraft.theWorld != null) for (Object object : minecraft.theWorld.playerEntities) if (object instanceof EntityPlayer) {
            EntityPlayer player = (EntityPlayer) object;
            if (player.getName().equalsIgnoreCase(value)) return player.getUniqueID();
        }
        return null;
    }
    private static String nameFor(UUID id, String fallback) {
        Minecraft minecraft = Minecraft.getMinecraft();
        if (minecraft.theWorld != null) for (Object object : minecraft.theWorld.playerEntities) if (object instanceof EntityPlayer) {
            EntityPlayer player = (EntityPlayer) object;
            if (player.getUniqueID().equals(id)) return player.getName();
        }
        return fallback;
    }
    private static String join(String[] values, int start) { StringBuilder builder = new StringBuilder(); for (int i=start;i<values.length;i++) { if (i > start) builder.append(' '); builder.append(values[i]); } return builder.toString(); }
    private static String names(List<LocalPlayerFlag> flags) { StringBuilder builder = new StringBuilder(); for (int i=0;i<Math.min(8, flags.size());i++) { if (i>0) builder.append(", "); builder.append(flags.get(i).lastKnownName).append(" (").append(flags.get(i).tag).append(")"); } return builder.toString(); }
    private static String safeMessage(Throwable failure) { String message = failure.getMessage(); return message == null || message.trim().isEmpty() ? "lookup unavailable" : message.replaceAll("[\\r\\n]", " "); }
    private static void chat(String message) { MyahChat.info(message); }
    private static void openScreen(GuiScreen screen) { ClientEvents.openAfterChat(screen); }
    @Override public List<String> addTabCompletionOptions(ICommandSender sender, String[] args, BlockPos position) {
        if (args.length == 1) return getListOfStringsMatchingLastWord(args, "gui", "online", "test", "hud", "compass", "cosmetics", "faker", "rank", "friends", "user", "f", "setup", "flag", "tag", "tags", "debug", "log");
        if (args.length == 2 && "log".equalsIgnoreCase(args[0])) return getListOfStringsMatchingLastWord(args, "all", "off", "status");
        if (args.length == 2 && "test".equalsIgnoreCase(args[0])) return getListOfStringsMatchingLastWord(args, "local", "online");
        if (args.length == 2 && ("user".equalsIgnoreCase(args[0]) || "users".equalsIgnoreCase(args[0]))) return getListOfStringsMatchingLastWord(args, "irc");
        if (args.length == 2 && "compass".equalsIgnoreCase(args[0])) {
            List<String> players = new ArrayList<String>();
            Minecraft minecraft = Minecraft.getMinecraft();
            if (minecraft.theWorld != null) for (Object value : minecraft.theWorld.playerEntities) {
                if (value instanceof EntityPlayer && value != minecraft.thePlayer) players.add(((EntityPlayer) value).getName());
            }
            players.add("off");
            return getListOfStringsMatchingLastWord(args, players.toArray(new String[players.size()]));
        }
        if (args.length == 2 && "flag".equalsIgnoreCase(args[0])) return getListOfStringsMatchingLastWord(args, "add", "remove", "info", "list");
        if (args.length == 2 && "tags".equalsIgnoreCase(args[0])) return getListOfStringsMatchingLastWord(args, "approve", "deny");
        if (args.length == 2 && "debug".equalsIgnoreCase(args[0])) return getListOfStringsMatchingLastWord(args, "overlay", "gui", "providers", "cache", "trap", "notifications", "fakewarn", "fakeuuidflag", "urchin", "fakeurchinflagwarning", "mockdataui", "gamestart", "ult", "mock");
        return Collections.emptyList();
    }
}
