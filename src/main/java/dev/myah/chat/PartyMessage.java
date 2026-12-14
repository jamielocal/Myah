package dev.myah.chat;

import net.minecraft.util.EnumChatFormatting;

/** Shared format for generated party messages, within Minecraft 1.8's command length limit. */
public final class PartyMessage {
    private PartyMessage() { }

    /**
     * The same text formatted for the local chat HUD instead of a party broadcast. Shares the
     * cleanup and length clamp so local and broadcast wording stay identical.
     */
    public static String local(String message) {
        return EnumChatFormatting.GRAY + "[" + EnumChatFormatting.WHITE + "Myah" + EnumChatFormatting.GRAY + "] : "
            + EnumChatFormatting.WHITE + clamp(message);
    }

    private static String clamp(String message) {
        return EnumChatFormatting.getTextWithoutFormattingCodes(message == null ? "" : message).replaceAll("[\\p{Cntrl}]", " ");
    }

    public static String command(String message) {
        String text = "[Myah] : " + clamp(message);
        return "/pc " + (text.length() > 96 ? text.substring(0, 93) + "..." : text);
    }
}
