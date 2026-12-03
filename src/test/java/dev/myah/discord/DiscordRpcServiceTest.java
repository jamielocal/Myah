package dev.myah.discord;

import static org.junit.Assert.assertEquals;
import org.junit.Test;

public final class DiscordRpcServiceTest {
    @Test public void framesUseDiscordLittleEndianHeader() {
        byte[] frame = DiscordRpcService.frame(1, "{}");
        assertEquals(10, frame.length); assertEquals(1, frame[0]); assertEquals(2, frame[4]); assertEquals('{', frame[8]);
    }
}
