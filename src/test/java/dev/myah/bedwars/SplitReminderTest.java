package dev.myah.bedwars;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import dev.myah.config.MyahConfig;
import java.util.Arrays;
import java.util.HashSet;
import org.junit.Test;

public class SplitReminderTest {
    private static SplitReminder withTeam(String... mates) {
        SplitReminder reminder = new SplitReminder(new MyahConfig());
        reminder.addTeammates(new HashSet<String>(Arrays.asList(mates)));
        return reminder;
    }

    @Test
    public void remindsWhenYouAndATeammateDieCloseTogetherInEitherOrder() {
        SplitReminder reminder = withTeam("mate");
        assertNull(reminder.observe("Me was killed by Enemy.", "Me", 1000L));
        assertEquals("Mate", reminder.observe("Mate fell into the void.", "Me", 3000L));
        // The pair is used up; one more death alone does not repeat it.
        assertNull(reminder.observe("Mate fell into the void.", "Me", 4000L));
        assertEquals("Mate", reminder.observe("Me was Enemy's final #12.", "Me", 5000L));
    }

    @Test
    public void ignoresDeathsFarApartStrangersChatAndNonDeaths() {
        SplitReminder reminder = withTeam("mate");
        assertNull(reminder.observe("Me died.", "Me", 1000L));
        assertNull(reminder.observe("Mate died.", "Me", 1000L + SplitReminder.WINDOW_MS + 1L));
        reminder.reset();
        reminder.addTeammates(new HashSet<String>(Arrays.asList("mate")));
        assertNull(reminder.observe("Me died.", "Me", 1000L));
        assertNull(reminder.observe("Stranger died.", "Me", 1100L));
        assertNull(reminder.observe("Mate: I died", "Me", 1200L));
        assertNull(reminder.observe("Mate purchased Sharpened Swords", "Me", 1300L));
        assertNull(reminder.observe("Mate disconnected.", "Me", 1400L));
    }

    @Test
    public void finalKillsNeverRemind() {
        SplitReminder reminder = withTeam("mate");
        assertNull(reminder.observe("Me died.", "Me", 1000L));
        assertNull(reminder.observe("Mate was killed by Enemy. FINAL KILL!", "Me", 1100L));
        assertNull(reminder.observe("Mate died.", "Me", 1200L));
        SplitReminder own = withTeam("mate");
        assertNull(own.observe("Mate died.", "Me", 1000L));
        assertNull(own.observe("Me was killed by Enemy. FINAL KILL!", "Me", 1100L));
    }

    @Test
    public void rejectsAColourSharedByMoreThanATeam() {
        SplitReminder reminder = withTeam("a", "b", "c", "d");
        assertNull(reminder.observe("Me died.", "Me", 1000L));
        assertNull(reminder.observe("A died.", "Me", 1100L));
    }
}
