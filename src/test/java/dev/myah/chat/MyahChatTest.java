package dev.myah.chat;

import dev.myah.api.flags.PlayerFlag;
import java.util.Arrays;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public final class MyahChatTest {
    @Test public void formatsPerPlatformFlagHoverDetails() {
        java.util.List<PlayerFlag> flags = Arrays.asList(
            new PlayerFlag("urchin", "Blatant (U)", "Urchin Confirmed Cheater: aa, jrv", 1D, 1L),
            new PlayerFlag("local", "Closet", "Blacklist: bednuke", 1D, 1L));
        assertEquals("Urchin, Blacklist", MyahChat.flagPlatforms(flags));
        String hover = MyahChat.flagHover("Player", flags);
        assertTrue(hover.contains("Player | Confirmed Cheater | aa, jrv | U"));
        assertTrue(hover.contains("Player | Closet Cheater | bednuke | B"));
        assertEquals("\u00a7e[S]", MyahChat.iconText("sniper"));
        assertEquals("\u00a7c[X]", MyahChat.iconText("cheater"));
        assertEquals("\u00a76[!]", MyahChat.iconText("caution"));
        assertEquals("\u00a7b[C]", MyahChat.iconText("closet"));
    }

    @Test public void keepsMyahTagHoverFocusedOnTheReviewedReason() {
        assertEquals("Known sniper\nSecond reason", MyahChat.myahHover(Arrays.asList(
            new PlayerFlag("myah", "Community", "Known sniper", 1D, 1L),
            new PlayerFlag("myah", "Watch", "Second reason", 1D, 1L))));
    }
    @org.junit.Test public void formatsIrcWithStableAccountUid() {
        String line = MyahChat.formatIrc("myah_user", 42L, "hello");
        org.junit.Assert.assertEquals("[myah_user#42] : hello", line.replaceAll("\\u00a7.", ""));
    }
    @org.junit.Test public void formatsIrcWithoutATagWhenTheServerSendsNoId() {
        String line = MyahChat.formatIrc("myah_user", 0L, "hello");
        org.junit.Assert.assertEquals("[myah_user] : hello", line.replaceAll("\\u00a7.", ""));
    }
}
