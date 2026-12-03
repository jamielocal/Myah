package dev.myah.player;

import dev.myah.config.MyahConfig;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.EnumChatFormatting;

/**
 * Decides who counts as the local player's teammate: the same scoreboard team during a live BedWars game, or
 * a party member seen in party chat. As a {@link Predicate} it answers "should alerts ignore this player",
 * which is only true while the Teams module is enabled.
 */
public final class TeamService implements Predicate<EntityPlayer> {
    private static final Pattern PARTY_CHANGE = Pattern.compile("(?i)^([A-Za-z0-9_]{1,16})\\s+(?:has\\s+)?(joined|left) the party!?\\.?$");
    private static final Pattern PARTY_REMOVED = Pattern.compile("(?i)^([A-Za-z0-9_]{1,16}) has been removed from the party\\.?$");

    private final MyahConfig config;
    private final BooleanSupplier inGame;
    private final Set<String> partyMembers = new HashSet<String>();

    public TeamService(MyahConfig config, BooleanSupplier inGame) {
        this.config = config;
        this.inGame = inGame;
    }

    /** True when alerts should skip this player because Teams is on and they are a teammate. */
    @Override
    public boolean test(EntityPlayer player) {
        return config.teams.enabled && isTeammate(player);
    }

    public boolean isTeammate(EntityPlayer player) {
        Minecraft minecraft = Minecraft.getMinecraft();
        if (player == null || minecraft.thePlayer == null || player == minecraft.thePlayer) return false;
        // Lobby and pre-game scoreboards often lump everyone into one team, so only trust teams mid-game.
        if (inGame.getAsBoolean() && player.isOnSameTeam(minecraft.thePlayer)) return true;
        String name = player.getName();
        return name != null && partyMembers.contains(name.toLowerCase(Locale.ROOT));
    }

    public void onChat(String message) {
        applyPartyMessage(partyMembers, message);
    }

    public void reset() {
        partyMembers.clear();
    }

    Set<String> partyMembers() { return partyMembers; }

    /** Updates the lower-case party roster from one chat line; a /p list roster line adds every name it lists. */
    static void applyPartyMessage(Set<String> members, String message) {
        String text = EnumChatFormatting.getTextWithoutFormattingCodes(message == null ? "" : message).trim();
        String lower = text.toLowerCase(Locale.ROOT);
        if (lower.contains("not currently in a party") || lower.contains("not in a party")
            || lower.contains("party was disbanded") || lower.contains("you left the party")
            || lower.contains("you have been kicked from the party")) {
            members.clear();
            return;
        }
        for (String name : PartyStatsService.parsePartyMembers(text)) {
            if (name != null) members.add(name.toLowerCase(Locale.ROOT));
        }
        String partyText = text.replaceFirst("^(?:\\[[^]]+\\]\\s*)+", "");
        Matcher change = PARTY_CHANGE.matcher(partyText);
        if (change.matches()) {
            String name = change.group(1).toLowerCase(Locale.ROOT);
            if ("joined".equalsIgnoreCase(change.group(2))) members.add(name);
            else members.remove(name);
            return;
        }
        Matcher removed = PARTY_REMOVED.matcher(partyText);
        if (removed.matches()) members.remove(removed.group(1).toLowerCase(Locale.ROOT));
    }
}
