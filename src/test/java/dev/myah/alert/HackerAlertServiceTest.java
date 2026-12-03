package dev.myah.alert;

import dev.myah.bedwars.BedWarsGameState;
import dev.myah.config.MyahConfig;
import java.util.UUID;
import org.junit.Test;
import static org.junit.Assert.*;

public final class HackerAlertServiceTest {
    @Test public void notifiesOnceAcrossPregameStartRespawnAndRepeatedRefreshes() {
        HackerAlertService alerts = new HackerAlertService(new MyahConfig(), null);
        Object world = new Object();
        UUID player = UUID.randomUUID();
        alerts.updateGame(world, BedWarsGameState.PRE_GAME);
        assertTrue(alerts.firstNotice(player));
        alerts.updateGame(world, BedWarsGameState.IN_GAME);
        for (int refresh = 0; refresh < 1000; refresh++) {
            alerts.updateGame(world, BedWarsGameState.IN_GAME);
            assertFalse(alerts.firstNotice(player));
        }
        assertTrue(alerts.firstNotice(UUID.randomUUID()));
        alerts.updateGame(world, BedWarsGameState.ENDED);
        assertFalse(alerts.firstNotice(player));
    }

    @Test public void allowsOneNoticeInTheNextGameAndAfterDisconnect() {
        HackerAlertService alerts = new HackerAlertService(new MyahConfig(), null);
        UUID player = UUID.randomUUID();
        Object world = new Object();
        alerts.updateGame(world, BedWarsGameState.IN_GAME);
        assertTrue(alerts.firstNotice(player));
        alerts.updateGame(world, BedWarsGameState.PRE_GAME);
        assertTrue(alerts.firstNotice(player));
        assertFalse(alerts.firstNotice(player));
        alerts.clear();
        alerts.updateGame(new Object(), BedWarsGameState.IN_GAME);
        assertTrue(alerts.firstNotice(player));
    }
}
