package dev.myah.lib;

/** One message in the public myah channel. The text is unfiltered; sanitise it for your renderer. */
public final class ChatMessage {
    public final long id;
    public final String username;
    public final String message;

    ChatMessage(long id, String username, String message) {
        this.id = id;
        this.username = username;
        this.message = message;
    }
}
