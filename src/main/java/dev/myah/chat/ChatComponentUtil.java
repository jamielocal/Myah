package dev.myah.chat;

import java.util.function.Function;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.IChatComponent;

/** Keeps chat interactions intact when a display rewrite would flatten components. */
public final class ChatComponentUtil {
    private ChatComponentUtil() { }

    public static IChatComponent replaceIfSafe(IChatComponent original, String replacement) {
        if (original == null || replacement == null || replacement.equals(original.getFormattedText()) || hasInteraction(original)) {
            return original;
        }
        return new ChatComponentText(replacement);
    }

    /**
     * Applies a text rewrite to a chat message. A plain message is flattened as before, which lets a
     * rewrite span sibling components. A message carrying click or hover events - every in-game
     * Hypixel message, where names are clickable - is instead rebuilt leaf by leaf so the rewrite
     * lands while the interactions survive, and is returned as-is when no leaf changes.
     */
    public static IChatComponent applyTextRewrite(IChatComponent original, Function<String, String> rewrite) {
        if (original == null || rewrite == null) return original;
        String flat = original.getFormattedText();
        String replaced = rewrite.apply(flat);
        if (replaced == null || replaced.equals(flat)) return original;
        if (!hasInteraction(original)) return new ChatComponentText(replaced);
        // A rewrite that only matches across component boundaries changes no single leaf. Rebuilding then
        // buys nothing, so the original message is handed back untouched and keeps its own interactions.
        return rewritesAnyLeaf(original, rewrite) ? rewriteLeaves(original, rewrite) : original;
    }

    private static boolean rewritesAnyLeaf(IChatComponent component, Function<String, String> rewrite) {
        if (component instanceof ChatComponentText) {
            String text = ((ChatComponentText) component).getChatComponentText_TextValue();
            String replaced = rewrite.apply(text);
            if (replaced != null && !replaced.equals(text)) return true;
        }
        for (IChatComponent sibling : component.getSiblings()) if (rewritesAnyLeaf(sibling, rewrite)) return true;
        return false;
    }

    private static IChatComponent rewriteLeaves(IChatComponent component, Function<String, String> rewrite) {
        IChatComponent copy;
        if (component instanceof ChatComponentText) {
            String text = ((ChatComponentText) component).getChatComponentText_TextValue();
            String replaced = rewrite.apply(text);
            copy = new ChatComponentText(replaced == null ? text : replaced);
        } else {
            copy = component.createCopy();
            copy.getSiblings().clear();
        }
        if (component.getChatStyle() != null) copy.setChatStyle(component.getChatStyle().createShallowCopy());
        for (IChatComponent sibling : component.getSiblings()) copy.appendSibling(rewriteLeaves(sibling, rewrite));
        return copy;
    }

    private static boolean hasInteraction(IChatComponent component) {
        if (component.getChatStyle() != null
            && (component.getChatStyle().getChatClickEvent() != null || component.getChatStyle().getChatHoverEvent() != null)) {
            return true;
        }
        for (IChatComponent sibling : component.getSiblings()) if (hasInteraction(sibling)) return true;
        return false;
    }
}
