package dev.myah.user;

import dev.myah.config.MyahConfig;
import dev.myah.debug.MyahLog;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;

/**
 * Optional party automation for myah friends on Hypixel. Both behaviours are opt-in because they
 * send real chat commands, and every command is rate limited so the client cannot spam the server.
 */
public final class PartyAutomationService {
    /** "[MVP+] Name has invited you to join their party!" - the line Hypixel sends the invitee. */
    private static final Pattern INVITE_RECEIVED =
        Pattern.compile("(?i)^(?:\\[[^\\]]*\\]\\s*)*([A-Za-z0-9_]{1,16}) has invited you to join their party!.*$");
    private static final String HYPIXEL = "hypixel.net";
    private static final long COMMAND_GAP_MS = 1500L;
    private static final long INVITE_COOLDOWN_MS = 5 * 60 * 1000L;
    private static final long ACCEPT_COOLDOWN_MS = 30 * 1000L;
    private static final long FRIEND_REFRESH_MS = 5 * 60 * 1000L;
    private final MyahConfig config;
    private final UserService users;
    /** Friend Minecraft names seen this session; an invite is only accepted from one of these. */
    private final Set<String> friendNames = java.util.Collections.newSetFromMap(new java.util.concurrent.ConcurrentHashMap<String, Boolean>());
    private final Map<String, Long> lastInvite = new HashMap<String, Long>();
    private final Map<String, Long> lastAccept = new HashMap<String, Long>();
    private long lastCommand;
    private long lastFriendRefresh;
    private boolean refreshPending;

    public PartyAutomationService(MyahConfig config, UserService users) {
        this.config = config;
        this.users = users;
    }

    /** Keeps the roster fresh so an invite from a friend in another lobby is still recognised. */
    public void tick() {
        if (!enabled() || !onHypixel() || refreshPending) return;
        long now = System.currentTimeMillis();
        if (now - lastFriendRefresh < FRIEND_REFRESH_MS) return;
        lastFriendRefresh = now;
        refreshPending = true;
        users.listFriends().whenComplete((friends, failure) -> {
            refreshPending = false;
            if (failure == null && friends != null) rememberAll(friends);
        });
    }

    public void updateFriends(Collection<UserService.FriendPresence> friends) {
        rememberAll(friends);
    }

    public boolean isFriend(String minecraftName) {
        return minecraftName != null && friendNames.contains(minecraftName.toLowerCase(Locale.ROOT));
    }

    /** Invites a myah friend who just appeared on the same server. */
    public void onFriendJoined(UserService.FriendPresence friend) {
        if (friend == null) return;
        remember(friend);
        if (!config.automation.autoPartyInvite || !onHypixel()) return;
        String name = friend.getMinecraftName();
        if (!validName(name)) return;
        long now = System.currentTimeMillis();
        Long previous = lastInvite.get(name.toLowerCase(Locale.ROOT));
        if (previous != null && now - previous < INVITE_COOLDOWN_MS) return;
        if (!send("/party invite " + name)) return;
        lastInvite.put(name.toLowerCase(Locale.ROOT), now);
        MyahLog.debug("party automation invited friend " + name);
    }

    /** Accepts a party invite, but only when the inviter is a known myah friend. */
    public void onChat(String plainMessage) {
        if (!config.automation.autoPartyAccept || plainMessage == null || !onHypixel()) return;
        Matcher matcher = INVITE_RECEIVED.matcher(plainMessage.trim());
        if (!matcher.matches()) return;
        String inviter = matcher.group(1);
        String key = inviter.toLowerCase(Locale.ROOT);
        if (!friendNames.contains(key)) {
            MyahLog.debug("party automation ignored an invite from " + inviter + "; not a myah friend");
            return;
        }
        long now = System.currentTimeMillis();
        Long previous = lastAccept.get(key);
        if (previous != null && now - previous < ACCEPT_COOLDOWN_MS) return;
        if (!send("/party accept " + inviter)) return;
        lastAccept.put(key, now);
        MyahLog.debug("party automation accepted an invite from friend " + inviter);
    }

    public void reset() {
        friendNames.clear();
        lastInvite.clear();
        lastAccept.clear();
        lastFriendRefresh = 0L;
        refreshPending = false;
    }

    private void rememberAll(Collection<UserService.FriendPresence> friends) {
        if (friends == null) return;
        for (UserService.FriendPresence friend : friends) remember(friend);
    }

    private void remember(UserService.FriendPresence friend) {
        if (friend == null) return;
        String name = friend.getMinecraftName();
        if (validName(name)) friendNames.add(name.toLowerCase(Locale.ROOT));
    }

    private boolean enabled() {
        return users.isSignedIn() && (config.automation.autoPartyInvite || config.automation.autoPartyAccept);
    }

    private static boolean onHypixel() {
        Minecraft minecraft = Minecraft.getMinecraft();
        if (minecraft.getCurrentServerData() == null) return false;
        return HYPIXEL.equals(UserService.normalizeServerAddress(minecraft.getCurrentServerData().serverIP));
    }

    private static boolean validName(String name) {
        return name != null && name.matches("[A-Za-z0-9_]{1,16}");
    }

    /** Shared gap so an invite and an accept can never land in the same tick burst. */
    private boolean send(final String command) {
        long now = System.currentTimeMillis();
        if (now - lastCommand < COMMAND_GAP_MS) return false;
        lastCommand = now;
        Minecraft.getMinecraft().addScheduledTask(new Runnable() {
            @Override public void run() {
                Minecraft minecraft = Minecraft.getMinecraft();
                if (minecraft.thePlayer != null) minecraft.thePlayer.sendChatMessage(command);
            }
        });
        return true;
    }
}
