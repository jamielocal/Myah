package dev.myah.bedwars;

import dev.myah.alert.TrapEvent;
import dev.myah.config.MyahConfig;
import dev.myah.core.TaskExecutor;
import java.util.concurrent.TimeUnit;
import net.minecraft.client.Minecraft;

/** Sends optional, rate-limited game chat only after a local BedWars event. */
public final class GameAutomationService {
    /** Beds are destroyed 34 minutes into a game; the party notices lead it by these minutes. */
    static final long BED_DESTRUCTION_MINUTES = 34L;
    static final long[] BED_WARNING_MINUTES = { 3L, 1L };
    private final MyahConfig config;
    private final TaskExecutor executor;
    private long lastMessage;
    /** Identifies the current game so a notice from an abandoned game never reaches party chat. */
    private volatile long gameGeneration;
    private volatile boolean inGame;

    public GameAutomationService(MyahConfig config, TaskExecutor executor) {
        this.config = config;
        this.executor = executor;
    }

    public void onStateChanged(BedWarsGameState previous, BedWarsGameState current) {
        if (current == BedWarsGameState.IN_GAME && previous != BedWarsGameState.IN_GAME) {
            inGame = true;
            scheduleBedWarnings(++gameGeneration);
            if (config.automation.autoGl) send("gl hf");
        }
        if (current != BedWarsGameState.IN_GAME && previous == BedWarsGameState.IN_GAME) {
            inGame = false;
            gameGeneration++;
        }
        if (current == BedWarsGameState.ENDED && previous == BedWarsGameState.IN_GAME && config.automation.autoGg) send("gg");
    }

    private void scheduleBedWarnings(final long generation) {
        for (final long minutes : BED_WARNING_MINUTES) {
            executor.scheduler().schedule(new Runnable() {
                @Override public void run() {
                    Minecraft.getMinecraft().addScheduledTask(new Runnable() {
                        @Override public void run() { announceBedWarning(generation, minutes); }
                    });
                }
            }, bedWarningDelayMs(minutes), TimeUnit.MILLISECONDS);
        }
    }

    private void announceBedWarning(long generation, long minutes) {
        if (generation != gameGeneration || !inGame) return;
        if (!config.automation.partyNotifier || !config.automation.partyOnBedTimer) return;
        sendParty(bedWarningMessage(minutes), () -> config.automation.partyOnBedTimer);
    }

    static long bedWarningDelayMs(long minutesBefore) {
        return (BED_DESTRUCTION_MINUTES - minutesBefore) * 60L * 1000L;
    }

    static String bedWarningMessage(long minutesBefore) {
        return "Bed Gone! in " + minutesBefore + "m";
    }

    public void onTrap(TrapEvent event) {
        if (config.automation.partyNotifier && config.automation.partyOnTrap && event != null)
            sendParty("Trap: " + safe(event.getType()), () -> config.automation.partyOnTrap);
    }

    private void sendParty(String message, java.util.function.BooleanSupplier enabled) {
        final long generation = gameGeneration;
        send(dev.myah.chat.PartyMessage.command(message),
            () -> generation == gameGeneration && config.automation.partyNotifier && enabled.getAsBoolean());
    }

    private void send(String message) {
        send(message, null);
    }

    private void send(String message, java.util.function.BooleanSupplier stillWanted) {
        long now = System.currentTimeMillis();
        // Raise the gap before queueing: repeated retries of one message must not bypass it.
        if (now - lastMessage < 3000L) return;
        lastMessage = now;
        Minecraft.getMinecraft().addScheduledTask(new Runnable() { @Override public void run() {
            Minecraft minecraft = Minecraft.getMinecraft();
            if (minecraft.thePlayer != null) dev.myah.chat.LocalChatQueue.send(message, stillWanted, 15000L);
        }});
    }

    private static String safe(String value) { return (value == null ? "" : value).replaceAll("[^A-Za-z0-9_+.-]", ""); }
}
