package dev.myah.chat;

import java.util.function.Function;
import net.minecraft.event.ClickEvent;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.ChatStyle;
import net.minecraft.util.IChatComponent;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

public final class ChatComponentUtilTest {
    @Test public void doesNotFlattenInteractiveMessages() {
        ChatComponentText message = new ChatComponentText("[click]");
        message.setChatStyle(new ChatStyle().setChatClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/test")));

        assertSame(message, ChatComponentUtil.replaceIfSafe(message, "rewritten"));
    }

    @Test public void keepsClickEventsWhenARewriteChangesInteractiveChat() {
        ChatComponentText root = new ChatComponentText("\u00a7aParty \u00a77> ");
        ChatComponentText name = new ChatComponentText("\u00a7bPlayer");
        name.setChatStyle(new ChatStyle().setChatClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/p accept Player")));
        root.appendSibling(name);
        root.appendSibling(new ChatComponentText("\u00a77 has 100 stars"));

        IChatComponent rewritten = ChatComponentUtil.applyTextRewrite(root, new Function<String, String>() {
            @Override public String apply(String text) { return text.replace("100", "999"); }
        });

        assertNotSame(root, rewritten);
        assertTrue(rewritten.getFormattedText().contains("999"));
        assertEquals("/p accept Player", clickValue(rewritten));
    }

    private static String clickValue(IChatComponent component) {
        if (component.getChatStyle() != null && component.getChatStyle().getChatClickEvent() != null) {
            return component.getChatStyle().getChatClickEvent().getValue();
        }
        for (IChatComponent sibling : component.getSiblings()) {
            String value = clickValue(sibling);
            if (value != null) return value;
        }
        return null;
    }

    @Test public void keepsClickEventsInheritedFromTheRootComponent() {
        ChatComponentText root = new ChatComponentText("\u00a7aClick here: ");
        root.setChatStyle(new ChatStyle().setChatClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/party accept")));
        root.appendSibling(new ChatComponentText("\u00a7bPlayer"));
        root.appendSibling(new ChatComponentText(" has 100 stars"));

        IChatComponent rewritten = ChatComponentUtil.applyTextRewrite(root, new Function<String, String>() {
            @Override public String apply(String text) { return text.replace("100", "999"); }
        });

        assertEquals("/party accept", clickValue(rewritten));
        assertEquals("/party accept", clickValue(rewritten.getSiblings().get(0)));
    }

    @Test public void keepsClickEventsNestedTwoLevelsDeep() {
        ChatComponentText root = new ChatComponentText("");
        ChatComponentText branch = new ChatComponentText("\u00a77> ");
        ChatComponentText leaf = new ChatComponentText("\u00a7bPlayer");
        leaf.setChatStyle(new ChatStyle().setChatClickEvent(new ClickEvent(ClickEvent.Action.SUGGEST_COMMAND, "/msg Player ")));
        branch.appendSibling(leaf);
        root.appendSibling(branch);
        root.appendSibling(new ChatComponentText(" joined with 100 stars"));

        IChatComponent rewritten = ChatComponentUtil.applyTextRewrite(root, new Function<String, String>() {
            @Override public String apply(String text) { return text.replace("100", "999"); }
        });

        assertTrue(rewritten.getFormattedText().contains("999"));
        assertEquals("/msg Player ", clickValue(rewritten));
    }

    @Test public void leavesInteractiveChatUntouchedWhenNoLeafActuallyChanges() {
        ChatComponentText root = new ChatComponentText("");
        ChatComponentText name = new ChatComponentText("\u00a7bPlayer");
        name.setChatStyle(new ChatStyle().setChatClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/p accept Player")));
        root.appendSibling(name);
        root.appendSibling(new ChatComponentText(" joined"));

        // The rewrite only matches across the sibling boundary, so no single leaf changes.
        IChatComponent rewritten = ChatComponentUtil.applyTextRewrite(root, new Function<String, String>() {
            @Override public String apply(String text) { return text.replace("Player\u00a7r joined", "Player (myah) joined"); }
        });

        assertSame(root, rewritten);
    }
}
