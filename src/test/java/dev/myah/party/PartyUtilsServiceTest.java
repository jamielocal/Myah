package dev.myah.party;

import org.junit.Assert;
import org.junit.Test;

public final class PartyUtilsServiceTest {
    @Test public void onlyParsesCommandsFromPartyChat() {
        Assert.assertEquals("!rq 4v4", PartyUtilsService.commandText("Party > [MVP+] Player: !rq 4v4"));
        Assert.assertNull(PartyUtilsService.commandText("Guild > Player: !rq 4v4"));
    }

    @Test public void mapsSupportedQueueModes() {
        Assert.assertEquals("bedwars_eight_one", PartyUtilsService.queueId("1v"));
        Assert.assertEquals("bedwars_two_four", PartyUtilsService.queueId("4v4"));
        Assert.assertNull(PartyUtilsService.queueId("6v"));
    }
}
