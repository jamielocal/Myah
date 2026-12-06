package dev.myah.chat;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiChat;
import net.minecraft.entity.player.EntityPlayer;

/**
 * Queue for client-generated chat that must not be sent while Grim would read the client as moving.
 *
 * <p>Grim's {@code ChatC} ("Moving while chatting", stable key
 * {@code grim.chat.moving_while_chatting}) runs on the incoming chat packet and flags when any of
 * three server-side states read as moving. On a 1.8.9 client only two of them can be true:
 *
 * <ul>
 *   <li><b>sprinting</b> - the server saw a {@code START_SPRINTING} entity action with no matching
 *       {@code STOP_SPRINTING} (Grim tracks this from {@code C0BPacketEntityAction}, so it is the
 *       state the <em>server</em> believes, not {@code EntityPlayerSP.isSprinting()} locally).</li>
 *   <li><b>sneaking</b> - the same, from {@code START_SNEAKING}/{@code STOP_SNEAKING}. Grim only
 *       considers this for clients older than 1.15 or on 1.21.9+, and 1.8.9 is in the first group.</li>
 *   <li><b>input</b> - held movement keys, but only for clients on 1.21.2+ which send their input
 *       state in a packet. 1.8.9 never reports it, so it is deliberately not part of the local gate
 *       (doing so would delay automation every time the player walks, for no benefit).</li>
 * </ul>
 *
 * <p>A real player cannot hit this: opening the chat screen releases the movement keys and stops
 * sprinting before a message can be sent. Myah's automation sends chat in the background, so it must
 * wait for the same neutral state. Grim also cancels the packet when it flags, so a message sent
 * while moving is silently dropped rather than merely recorded - queueing both avoids the flag and
 * stops automation from losing messages.
 *
 * <p>Nothing is forged. The queue never sends an entity action or fakes a packet; it simply holds
 * the message until the client's own state already reads as stationary, so the chat packet is
 * indistinguishable from one a player typed. Note that a message can be held for as long as the
 * player keeps sprinting or sneaking, which is why {@code ChatC.exempt-regex} exists server-side.
 */
public final class LocalChatQueue {
    private static final int MAX_PENDING = 32;
    private static final List<Pending> pending = new ArrayList<Pending>();
    /**
     * Set while a queued message is delivered, so any nested movement read during the send also
     * reports neutral and cannot re-queue against itself.
     */
    private static boolean sending;
    private LocalChatQueue() { }

    /**
     * Shows a message in the local chat HUD only. No packet is built, so this is safe at any move
     * state and never reaches a server chat check. Use this for anything the player only needs to
     * read themselves - warnings, confirmations, status - as opposed to a real server command.
     */
    public static void local(final String message) {
        if (message == null || message.length() == 0) return;
        Minecraft minecraft = Minecraft.getMinecraft();
        if (minecraft == null) return;
        minecraft.addScheduledTask(new Runnable() {
            @Override public void run() {
                Minecraft client = Minecraft.getMinecraft();
                if (client.thePlayer != null) client.thePlayer.addChatMessage(new net.minecraft.util.ChatComponentText(message));
            }
        });
    }

    /** Queues a command and delivers it at the next neutral move state. */
    public static void send(String message) {
        enqueue(message, null, 0L);
    }

    /** Queues a command that stops being valid after {@code lifetimeMs} milliseconds. */
    public static void send(String message, long lifetimeMs) {
        enqueue(message, null, lifetimeMs);
    }

    /** Queues a command that is re-checked on delivery, e.g. an already disabled party notifier. */
    public static void send(String message, java.util.function.BooleanSupplier stillWanted, long lifetimeMs) {
        enqueue(message, stillWanted, lifetimeMs);
    }

    /**
     * Delivers at most one queued message once per client tick. Call from the END phase of the
     * client tick so the movement state reflects what the player actually did this tick.
     */
    public static void tick(Minecraft minecraft) {
        if (minecraft == null || minecraft.thePlayer == null || minecraft.getNetHandler() == null) return;
        long now = System.currentTimeMillis();
        Pending next;
        synchronized (pending) {
            for (Iterator<Pending> values = pending.iterator(); values.hasNext();) {
                Pending value = values.next();
                if (value.expired(now) || !value.stillWanted()) values.remove();
            }
            if (pending.isEmpty()) return;
            next = pending.get(0);
        }
        if (blockingState(minecraft, minecraft.thePlayer) != null) {
            // Keep the head in place: order matters for rate limits and for game-scoped alerts.
            return;
        }
        synchronized (pending) {
            if (pending.isEmpty() || pending.get(0) != next) return;
            pending.remove(0);
        }
        sending = true;
        try {
            minecraft.thePlayer.sendChatMessage(next.message);
        } finally {
            sending = false;
        }
    }

    /** True while a queued message is being delivered. */
    public static boolean sending() {
        return sending;
    }

    public static int size() {
        synchronized (pending) { return pending.size(); }
    }

    public static void clear() {
        synchronized (pending) { pending.clear(); }
    }

    /** True when a chat packet sent right now would carry a state Grim's ChatC flags. */
    public static boolean movementClaimed(Minecraft minecraft, EntityPlayer player) {
        return blockingState(minecraft, player) != null;
    }

    /**
     * Returns the name of the state that would trip ChatC right now, or {@code null} when sending is
     * safe. Typing in the chat screen always counts as safe: that is the one case the server already
     * expects, and the movement state is genuinely cleared there.
     */
    public static String blockingState(Minecraft minecraft, EntityPlayer player) {
        if (player == null || sending) return null;
        if (minecraft != null && minecraft.currentScreen instanceof GuiChat) return null;
        return blockingState(player.isSprinting(), player.isSneaking());
    }

    /**
     * The decision itself, split out so it can be asserted without a live client.
     *
     * <p>Mirrors Grim's {@code isVerboseSprinting}/{@code isVerboseSneaking}. Both are server-side
     * states driven by entity action packets, so on 1.8.9 the local flags are the closest correct
     * proxy: {@code EntityPlayerSP} only sets them, and only sends the matching entity action, under
     * the same conditions. Held movement keys are deliberately excluded - Grim's input branch needs a
     * 1.21.2+ client, and gating on keys alone would stall automation during ordinary walking.
     */
    public static String blockingState(boolean sprinting, boolean sneaking) {
        if (sprinting) return "sprinting";
        if (sneaking) return "sneaking";
        return null;
    }

    private static void enqueue(String message, java.util.function.BooleanSupplier stillWanted, long lifetimeMs) {
        if (message == null || message.length() == 0) return;
        long expiresAt = lifetimeMs <= 0L ? 0L : System.currentTimeMillis() + lifetimeMs;

        synchronized (pending) {
            for (Pending value : pending) if (value.message.equals(message)) return;
            if (pending.size() >= MAX_PENDING) return;
            pending.add(new Pending(message, stillWanted, expiresAt));
        }
    }

    private static final class Pending {
        final String message;
        final java.util.function.BooleanSupplier stillWanted;
        final long expiresAt;

        Pending(String message, java.util.function.BooleanSupplier stillWanted, long expiresAt) {
            this.message = message;
            this.stillWanted = stillWanted;
            this.expiresAt = expiresAt;
        }

        boolean expired(long now) {
            return expiresAt > 0L && now >= expiresAt;
        }

        boolean stillWanted() {
            if (stillWanted == null) return true;
            try {
                return stillWanted.getAsBoolean();
            } catch (RuntimeException failure) {
                return false;
            }
        }
    }
}
