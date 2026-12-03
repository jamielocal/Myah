package dev.myah.chat;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.network.NetworkPlayerInfo;
import net.minecraft.scoreboard.ScorePlayerTeam;

/** Applies scoreboard team colors to complete Minecraft name tokens on the client thread. */
public final class PlayerNames {
    private PlayerNames() { }

    public static String colorize(String text) {
        Minecraft minecraft = Minecraft.getMinecraft();
        if (minecraft == null || minecraft.theWorld == null || minecraft.getNetHandler() == null) return text;
        Map<String, String> colors = new HashMap<String, String>();
        for (NetworkPlayerInfo info : minecraft.getNetHandler().getPlayerInfoMap()) {
            ScorePlayerTeam team = info.getPlayerTeam();
            if (team != null) {
                String color = teamColor(team.getColorPrefix());
                if (!color.isEmpty()) colors.put(info.getGameProfile().getName().toLowerCase(Locale.ROOT), color);
            }
        }
        return colorize(text, colors);
    }

    static String teamColor(String prefix) {
        String color = "";
        if (prefix != null) for (int index = 0; index + 1 < prefix.length(); index++) {
            if (prefix.charAt(index) != '\u00a7') continue;
            char code = Character.toLowerCase(prefix.charAt(++index));
            if ("0123456789abcdef".indexOf(code) >= 0) color = "\u00a7" + code;
            else if (code == 'r') color = "";
        }
        return color;
    }

    static String colorize(String text, Map<String, String> colors) {
        if (text == null || text.isEmpty() || colors.isEmpty()) return text;
        StringBuilder output = new StringBuilder();
        String restore = "\u00a7r";
        for (int index = 0; index < text.length();) {
            char value = text.charAt(index);
            if (value == '\u00a7' && index + 1 < text.length()) {
                char code = Character.toLowerCase(text.charAt(index + 1));
                if ("0123456789abcdefr".indexOf(code) >= 0) restore = text.substring(index, index + 2);
                output.append(text, index, index + 2);
                index += 2;
            } else if (nameCharacter(value)) {
                int end = index + 1;
                while (end < text.length() && nameCharacter(text.charAt(end))) end++;
                String name = text.substring(index, end);
                String color = colors.get(name.toLowerCase(Locale.ROOT));
                if (color != null) output.append(color);
                output.append(name);
                if (color != null) output.append(restore);
                index = end;
            } else {
                output.append(value);
                index++;
            }
        }
        return output.toString();
    }

    private static boolean nameCharacter(char value) {
        return value >= 'a' && value <= 'z' || value >= 'A' && value <= 'Z'
            || value >= '0' && value <= '9' || value == '_';
    }
}
