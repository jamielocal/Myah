package dev.myah.chat;

import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.util.ChatComponentText;

/** Local-only chat easter egg. */
public final class EasterEgg {
    private static final String TRIGGER = "i still miss you";
    private static final String RESPONSE = "ily ariel <3 - j";

    private EasterEgg() { }

    public static void triggerIfMatched(String message) {
        if (!matchesTrigger(message)) return;
        Minecraft.getMinecraft().addScheduledTask(new Runnable() {
            @Override public void run() {
                Minecraft minecraft = Minecraft.getMinecraft();
                if (minecraft.thePlayer != null) minecraft.thePlayer.addChatMessage(new ChatComponentText(RESPONSE));
            }
        });
    }

    static boolean matchesTrigger(String message) {
        return message != null && TRIGGER.equals(message.trim().toLowerCase(Locale.ROOT));
    }
}
