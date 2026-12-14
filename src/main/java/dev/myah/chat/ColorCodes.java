package dev.myah.chat;

/** Minecraft colour codes as opaque ARGB. */
public final class ColorCodes {
    private ColorCodes() { }

    /** ARGB for a colour code character ('0'-'9', 'a'-'f', either case); 0 for styles, resets, and unknown characters. */
    public static int argb(char code) {
        switch (Character.toLowerCase(code)) {
            case '0': return 0xFF000000; case '1': return 0xFF0000AA; case '2': return 0xFF00AA00; case '3': return 0xFF00AAAA;
            case '4': return 0xFFAA0000; case '5': return 0xFFAA00AA; case '6': return 0xFFFFAA00; case '7': return 0xFFAAAAAA;
            case '8': return 0xFF555555; case '9': return 0xFF5555FF; case 'a': return 0xFF55FF55; case 'b': return 0xFF55FFFF;
            case 'c': return 0xFFFF5555; case 'd': return 0xFFFF55FF; case 'e': return 0xFFFFFF55; case 'f': return 0xFFFFFFFF;
            default: return 0;
        }
    }
}
