package dev.myah.player;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.google.gson.Gson;
import dev.myah.config.MyahConfig;
import java.util.HashSet;
import java.util.Set;
import org.junit.Test;

public class TeamServiceTest {
    @Test
    public void rosterLineAddsEveryMemberLowerCased() {
        Set<String> members = new HashSet<String>();
        TeamService.applyPartyMessage(members, "Party Members: [MVP+] Alice ● Bob_2 ●");
        assertTrue(members.contains("alice"));
        assertTrue(members.contains("bob_2"));
    }

    @Test
    public void joinAndLeaveMessagesUpdateTheRoster() {
        Set<String> members = new HashSet<String>();
        TeamService.applyPartyMessage(members, "[VIP] Carol joined the party.");
        assertTrue(members.contains("carol"));
        TeamService.applyPartyMessage(members, "[VIP] Carol has left the party.");
        assertFalse(members.contains("carol"));
    }

    @Test
    public void removedMemberIsDropped() {
        Set<String> members = new HashSet<String>();
        members.add("dave");
        TeamService.applyPartyMessage(members, "Dave has been removed from the party.");
        assertFalse(members.contains("dave"));
    }

    @Test
    public void disbandOrNoPartyClearsTheRoster() {
        Set<String> members = new HashSet<String>();
        members.add("erin");
        TeamService.applyPartyMessage(members, "§eThe party was disbanded because all invites expired.");
        assertTrue(members.isEmpty());
        members.add("erin");
        TeamService.applyPartyMessage(members, "You are not currently in a party.");
        assertTrue(members.isEmpty());
    }

    @Test
    public void unrelatedChatLeavesRosterAlone() {
        Set<String> members = new HashSet<String>();
        members.add("frank");
        TeamService.applyPartyMessage(members, "Frank: anyone joined the party yet?");
        assertEquals(1, members.size());
    }

    @Test
    public void teamsDefaultsOnIncludingForOlderConfigs() {
        assertTrue(new MyahConfig().teams.enabled);
        assertTrue(new MyahConfig().teams.fadeCloseTeammates);
        MyahConfig old = new Gson().fromJson("{\"bedDistance\":{\"enabled\":true}}", MyahConfig.class);
        assertTrue(old.teams.enabled);
        assertTrue(old.teams.fadeCloseTeammates);
    }
}
