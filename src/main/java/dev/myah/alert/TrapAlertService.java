package dev.myah.alert;

import dev.myah.config.MyahConfig;
import dev.myah.bedwars.GameAutomationService;
import dev.myah.debug.MyahLog;

public final class TrapAlertService {
    private final TrapParser parser = new TrapParser();
    private final MyahConfig config;
    private final GameAutomationService automation;
    private long lastTrigger;

    public TrapAlertService(MyahConfig config, GameAutomationService automation) { this.config = config; this.automation = automation; }
    public void onChat(String message) { if (!config.alerts.enabled) return; TrapEvent event = parser.parse(message); if (event != null) handle(event); }
    public void test() { handle(new TrapEvent("TEST", "Enemy detected at your base")); }
    public void handle(TrapEvent event) {
        if (System.currentTimeMillis() - lastTrigger < 2500L) return;
        lastTrigger = System.currentTimeMillis();
        MyahLog.debug("Trap parser matched " + event.getType());
        automation.onTrap(event);
    }
}
