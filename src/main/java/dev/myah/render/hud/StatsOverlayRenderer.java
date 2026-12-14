package dev.myah.render.hud;

import dev.myah.api.flags.PlayerFlag;
import dev.myah.api.stats.PlayerStatsResult;
import dev.myah.config.MyahConfig;
import dev.myah.player.PlayerTracker;
import dev.myah.player.PlayerDisplayOverrides;
import dev.myah.player.TrackedPlayer;
import dev.myah.render.RenderPrimitives;
import dev.myah.render.font.FontManager;
import dev.myah.render.font.QuicksandFontRenderer;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.network.NetworkPlayerInfo;
import net.minecraft.client.renderer.GlStateManager;

/** Compact, information-first BedWars overlay. Rendering uses only cached player models. */
public final class StatsOverlayRenderer {
    private static final int MAX_ROWS = 32;
    private static final int ROWS_PER_PANEL = 16;
    private static final float PANEL_GAP = 8F;
    private static final float OUTER_PADDING = 7F;
    private static final float COLUMN_GAP = 9F;
    private static final float HEADER_HEIGHT = 23F;
    private static final float ROW_HEIGHT = 17F;
    private static final float BOTTOM_PADDING = 7F;
    private static final float CORNER_RADIUS = 8F;
    private static final float RAVEN_HEADER_HEIGHT = 20F;
    private static final float RAVEN_TABLE_HEADER_HEIGHT = 14F;
    private static final float RAVEN_GAP = 7F;
    private static final int RAVEN_ACCENT = 0xFF5D5FEF;
    private static final float MELLOW_HEADER_HEIGHT = 12F;
    private static final float MELLOW_ROW_HEIGHT = 12F;
    private static final int MELLOW_HEAD_SIZE = 8;
    private static final int MELLOW_HEAD_RESERVE = 10;
    private static final int MELLOW_COLUMN_GAP = 4;
    private final MyahConfig config;
    private final PlayerTracker players;
    private final PlayerDisplayOverrides overrides;
    private final FontManager fonts;

    public StatsOverlayRenderer(MyahConfig config, PlayerTracker players, PlayerDisplayOverrides overrides, FontManager fonts) {
        this.config = config;
        this.players = players;
        this.overrides = overrides;
        this.fonts = fonts;
    }

    public void render() {
        if (!config.overlay.enabled) return;
        List<String> columns = config.overlay.columns;
        List<TrackedPlayer> entries = sortedEntries(players.snapshot(), config.overlay.sort);
        ScaledResolution screen = new ScaledResolution(net.minecraft.client.Minecraft.getMinecraft());
        if (MyahConfig.OVERLAY_THEME_TENACITY.equals(config.overlay.theme)) {
            renderTenacity(entries, columns, screen);
        } else if (MyahConfig.OVERLAY_THEME_MELLOW.equals(config.overlay.theme)) {
            renderMellow(entries, columns, screen);
        } else {
            renderRaven(entries, columns, screen); // Atmosphere, the default theme
        }
    }

    /** Atmosphere's Raven bS-inspired layout using Myah's cached player models and renderer. */
    private void renderRaven(Collection<TrackedPlayer> entries, List<String> columns, ScaledResolution screen) {
        QuicksandFontRenderer heading = fonts.regular(9F);
        QuicksandFontRenderer body = fonts.regular(9F);
        List<Float> widths = widths(columns, entries, heading, body);
        for (int index = 0; index < columns.size(); index++) {
            if ("IGN".equalsIgnoreCase(columns.get(index))) {
                widths.set(index, Math.max(widths.get(index), heading.width("PLAYERS " + entries.size()) + 3F));
                break;
            }
        }
        float panelWidth = OUTER_PADDING * 2F;
        for (Float value : widths) panelWidth += value + COLUMN_GAP;
        panelWidth -= COLUMN_GAP;
        int panels = panelCount(entries.size());
        float tableWidth = panelWidth * panels + PANEL_GAP * (panels - 1);
        String brand = mockData() ? "myah [MOCK]" : "myah";
        String suffix = net.minecraft.client.Minecraft.getDebugFPS() + " FPS  |  " + serverName();
        float width = Math.max(tableWidth, body.width(brand) + body.width(suffix) + 16F);
        float tableHeight = RAVEN_TABLE_HEADER_HEIGHT + rowsPerPanel(entries.size()) * ROW_HEIGHT + BOTTOM_PADDING;
        float totalHeight = RAVEN_HEADER_HEIGHT + RAVEN_GAP + tableHeight;
        float scale = config.overlay.scale;
        float x = clamp(screen.getScaledWidth() * config.overlay.x, 4F, screen.getScaledWidth() - width * scale - 4F);
        float y = clamp(screen.getScaledHeight() * config.overlay.y, 4F, screen.getScaledHeight() - totalHeight * scale - 4F);
        int surface = (Math.max(80, Math.min(240, config.overlay.opacity)) << 24) | 0x0D0D15;

        org.lwjgl.opengl.GL11.glPushMatrix();
        try {
            org.lwjgl.opengl.GL11.glTranslatef(x, y, 0F);
            org.lwjgl.opengl.GL11.glScalef(scale, scale, 1F);
            RenderPrimitives.shadow(0F, 0F, width, RAVEN_HEADER_HEIGHT, 0F);
            RenderPrimitives.rect(0F, 0F, width, 2F, RAVEN_ACCENT);
            RenderPrimitives.rect(0F, 2F, width, RAVEN_HEADER_HEIGHT - 2F, surface);
            body.draw(brand, 5F, 6F, RAVEN_ACCENT);
            body.draw(suffix, width - 5F - body.width(suffix), 6F, 0xFFFFFFFF);

            float tableY = RAVEN_HEADER_HEIGHT + RAVEN_GAP;
            RenderPrimitives.shadow(0F, tableY, width, tableHeight, 0F);
            RenderPrimitives.rect(0F, tableY, width, RAVEN_TABLE_HEADER_HEIGHT, RAVEN_ACCENT);
            RenderPrimitives.rect(0F, tableY + RAVEN_TABLE_HEADER_HEIGHT, width,
                tableHeight - RAVEN_TABLE_HEADER_HEIGHT, surface);
            for (int panel = 0; panel < panels; panel++) {
                float panelX = panel * (panelWidth + PANEL_GAP);
                if (containsColumn(columns, "IGN")) {
                    heading.draw(panel == 0 ? "PLAYERS " + entries.size() : "PLAYERS", panelX + OUTER_PADDING, tableY + 3F, 0xFFFFFFFF);
                }
                float cursor = panelX + OUTER_PADDING;
                for (int index = 0; index < columns.size(); index++) {
                    String label = columns.get(index).toUpperCase(java.util.Locale.ROOT);
                    if (!"IGN".equalsIgnoreCase(label)) {
                        float labelX = cursor + (widths.get(index) - heading.width(label)) / 2F;
                        heading.draw(label, labelX, tableY + 3F, 0xFFD9DBE4);
                    }
                    cursor += widths.get(index) + COLUMN_GAP;
                }
            }

            int playerIndex = 0;
            for (TrackedPlayer player : entries) {
                int panel = playerIndex / ROWS_PER_PANEL;
                int row = playerIndex % ROWS_PER_PANEL;
                float panelX = panel * (panelWidth + PANEL_GAP);
                float top = tableY + RAVEN_TABLE_HEADER_HEIGHT + row * ROW_HEIGHT;
                if (row > 0) RenderPrimitives.rect(panelX + OUTER_PADDING, top, panelWidth - OUTER_PADDING * 2F, 1F, 0x1F777777);
                float cursor = panelX + OUTER_PADDING;
                for (int index = 0; index < columns.size(); index++) {
                    String column = columns.get(index);
                    String value = value(column, player);
                    float textX = "IGN".equalsIgnoreCase(column) ? cursor
                        : cursor + (widths.get(index) - body.width(value)) / 2F;
                    body.draw(value, textX, top + (ROW_HEIGHT - body.height()) / 2F + 1F, textColor(column, player));
                    cursor += widths.get(index) + COLUMN_GAP;
                }
                playerIndex++;
            }
        } finally {
            org.lwjgl.opengl.GL11.glPopMatrix();
        }
    }

    /** Mellow 5.1 mirrors its vanilla-tab presentation: compact rows, no card chrome or heads. */
    private void renderMellow(Collection<TrackedPlayer> entries, List<String> columns, ScaledResolution screen) {
        Minecraft minecraft = Minecraft.getMinecraft();
        FontRenderer font = minecraft.fontRendererObj;
        List<Integer> widths = new ArrayList<Integer>();
        for (String column : columns) {
            int columnWidth = font.getStringWidth(mellowHeader(column));
            for (TrackedPlayer player : entries) columnWidth = Math.max(columnWidth, font.getStringWidth(value(column, player)));
            if ("IGN".equalsIgnoreCase(column)) columnWidth = Math.max(58, columnWidth + MELLOW_HEAD_RESERVE);
            else columnWidth = Math.max(28, columnWidth + 4);
            widths.add(Math.min(120, columnWidth));
        }
        int panelWidth = 0;
        for (int index = 0; index < widths.size(); index++) panelWidth += widths.get(index) + (index == 0 ? 0 : MELLOW_COLUMN_GAP);
        int panels = panelCount(entries.size());
        int width = panelWidth * panels + (int) PANEL_GAP * (panels - 1);
        int height = mellowHeight(entries.size());
        float scale = config.overlay.scale;
        float x = clamp(screen.getScaledWidth() * config.overlay.x, 4F, screen.getScaledWidth() - width * scale - 4F);
        float y = clamp(screen.getScaledHeight() * config.overlay.y, 4F, screen.getScaledHeight() - height * scale - 4F);
        int alpha = Math.max(80, Math.min(240, config.overlay.opacity));
        int surface = (alpha << 24) | 0x151515;
        int header = (Math.min(255, alpha + 18) << 24) | 0x242424;
        int alternate = (Math.min(255, alpha + 8) << 24) | 0x1B1B1B;

        org.lwjgl.opengl.GL11.glPushMatrix();
        try {
            org.lwjgl.opengl.GL11.glTranslatef(x, y, 0F);
            org.lwjgl.opengl.GL11.glScalef(scale, scale, 1F);
            for (int panel = 0; panel < panels; panel++) {
                int panelX = panel * (panelWidth + (int) PANEL_GAP);
                RenderPrimitives.rect(panelX, 0F, panelWidth, height, surface);
                RenderPrimitives.rect(panelX, 0F, panelWidth, MELLOW_HEADER_HEIGHT, header);
                int cursor = panelX;
                for (int index = 0; index < columns.size(); index++) {
                    String column = columns.get(index);
                    String label = mellowHeader(column);
                    int textX = "IGN".equalsIgnoreCase(column) ? cursor + 2 + MELLOW_HEAD_RESERVE
                        : cursor + widths.get(index) - 2 - font.getStringWidth(label);
                    font.drawString(label, textX, 3F, 0xFFBEBEBE, false);
                    cursor += widths.get(index) + MELLOW_COLUMN_GAP;
                }
            }
            int playerIndex = 0;
            for (TrackedPlayer player : entries) {
                int panel = playerIndex / ROWS_PER_PANEL;
                int row = playerIndex % ROWS_PER_PANEL;
                int panelX = panel * (panelWidth + (int) PANEL_GAP);
                int top = (int) MELLOW_HEADER_HEIGHT + row * (int) MELLOW_ROW_HEIGHT;
                if ((row & 1) == 1) RenderPrimitives.rect(panelX, top, panelWidth, MELLOW_ROW_HEIGHT, alternate);
                int cursor = panelX;
                for (int index = 0; index < columns.size(); index++) {
                    String column = columns.get(index);
                    String value = value(column, player);
                    int textX;
                    if ("IGN".equalsIgnoreCase(column)) {
                        drawPlayerHead(minecraft, player, cursor + 2, top + 2, MELLOW_HEAD_SIZE);
                        textX = cursor + 2 + MELLOW_HEAD_RESERVE;
                    } else {
                        textX = cursor + widths.get(index) - 2 - font.getStringWidth(value);
                    }
                    font.drawString(value, textX, top + 3, textColor(column, player), false);
                    cursor += widths.get(index) + MELLOW_COLUMN_GAP;
                }
                playerIndex++;
            }
        } finally {
            org.lwjgl.opengl.GL11.glPopMatrix();
        }
    }

    private static String mellowHeader(String column) {
        if ("IGN".equalsIgnoreCase(column)) return "PLAYER";
        if ("Flags".equalsIgnoreCase(column)) return "TAGS";
        return column.toUpperCase(java.util.Locale.ROOT);
    }

    private static void drawPlayerHead(Minecraft minecraft, TrackedPlayer player, int x, int y, int size) {
        if (minecraft.getNetHandler() == null) return;
        NetworkPlayerInfo info = minecraft.getNetHandler().getPlayerInfo(player.getUuid());
        if (info == null || info.getLocationSkin() == null) return;
        GlStateManager.enableBlend();
        GlStateManager.color(1F, 1F, 1F, 1F);
        minecraft.getTextureManager().bindTexture(info.getLocationSkin());
        Gui.drawScaledCustomSizeModalRect(x, y, 8F, 8F, 8, 8, size, size, 64F, 64F);
        Gui.drawScaledCustomSizeModalRect(x, y, 40F, 8F, 8, 8, size, size, 64F, 64F);
    }

    /** Yuri and Pulsive share OG's data layout; only their card treatment differs. */
    private void renderTenacity(Collection<TrackedPlayer> entries, List<String> columns, ScaledResolution screen) {
        QuicksandFontRenderer heading = fonts.medium(10F);
        QuicksandFontRenderer body = fonts.regular(10F);
        List<Float> widths = widths(columns, entries, heading, body);
        float mockWidth = mockData() ? heading.width("MOCK") + COLUMN_GAP : 0F;
        float panelWidth = OUTER_PADDING * 2F;
        for (Float value : widths) panelWidth += value + COLUMN_GAP;
        panelWidth += mockWidth - COLUMN_GAP;
        int panels = panelCount(entries.size());
        float width = panelWidth * panels + PANEL_GAP * (panels - 1);
        float height = HEADER_HEIGHT + rowsPerPanel(entries.size()) * ROW_HEIGHT + BOTTOM_PADDING;
        float scale = config.overlay.scale;
        float x = clamp(screen.getScaledWidth() * config.overlay.x, 4F, screen.getScaledWidth() - width * scale - 4F);
        float y = clamp(screen.getScaledHeight() * config.overlay.y, 4F, screen.getScaledHeight() - height * scale - 4F);
        int alpha = Math.max(80, Math.min(240, config.overlay.opacity));
        int accent = 0xFF9274FF;
        int surface = (alpha << 24) | 0x111220;
        int header = (Math.min(245, alpha + 15) << 24) | 0x1D1C30;

        org.lwjgl.opengl.GL11.glPushMatrix();
        try {
            org.lwjgl.opengl.GL11.glTranslatef(x, y, 0F);
            org.lwjgl.opengl.GL11.glScalef(scale, scale, 1F);
            RenderPrimitives.shadow(0F, 0F, width, height, CORNER_RADIUS);
            RenderPrimitives.roundedRect(0F, 0F, width, height, CORNER_RADIUS, surface);
            RenderPrimitives.roundedRect(0F, 0F, width, HEADER_HEIGHT, CORNER_RADIUS, header);
            RenderPrimitives.rect(0F, CORNER_RADIUS, width, HEADER_HEIGHT - CORNER_RADIUS, header);
            RenderPrimitives.rect(0F, HEADER_HEIGHT - 1F, width, 1F, 0x553F3F45);
            RenderPrimitives.rect(0F, 0F, width, 2F, accent);

            for (int panel = 0; panel < panels; panel++) {
                float panelX = panel * (panelWidth + PANEL_GAP);
                float cursor = panelX + OUTER_PADDING + mockWidth;
                if (mockWidth > 0F) heading.draw("MOCK", panelX + OUTER_PADDING, (HEADER_HEIGHT - heading.height()) / 2F, 0xFFFFB85C);
                for (int index = 0; index < columns.size(); index++) {
                    String label = columns.get(index).toUpperCase(java.util.Locale.ROOT);
                    heading.draw(label, cursor + (widths.get(index) - heading.width(label)) / 2F,
                        (HEADER_HEIGHT - heading.height()) / 2F, 0xFFE8E8EB);
                    cursor += widths.get(index) + COLUMN_GAP;
                }
            }

            int playerIndex = 0;
            for (TrackedPlayer player : entries) {
                int panel = playerIndex / ROWS_PER_PANEL;
                int row = playerIndex % ROWS_PER_PANEL;
                float panelX = panel * (panelWidth + PANEL_GAP);
                float top = HEADER_HEIGHT + row * ROW_HEIGHT;
                if (row > 0) RenderPrimitives.rect(panelX + OUTER_PADDING, top, panelWidth - OUTER_PADDING * 2F, 1F, 0x1F777777);
                float cursor = panelX + OUTER_PADDING + mockWidth;
                for (int index = 0; index < columns.size(); index++) {
                    String column = columns.get(index);
                    String value = value(column, player);
                    float textX = "IGN".equalsIgnoreCase(column) ? cursor : cursor + (widths.get(index) - body.width(value)) / 2F;
                    body.draw(value, textX, top + (ROW_HEIGHT - body.height()) / 2F + 1F, textColor(column, player));
                    cursor += widths.get(index) + COLUMN_GAP;
                }
                playerIndex++;
            }
        } finally {
            org.lwjgl.opengl.GL11.glPopMatrix();
        }
    }

    private static String serverName() {
        net.minecraft.client.multiplayer.ServerData server = net.minecraft.client.Minecraft.getMinecraft().getCurrentServerData();
        String value = server == null || server.serverIP == null || server.serverIP.trim().isEmpty() ? "Singleplayer" : server.serverIP;
        return dev.myah.core.MyahCore.isAvailable() ? dev.myah.core.MyahCore.get().displayFaker().redact(value) : value;
    }

    private static float clamp(float value, float minimum, float maximum) {
        return Math.max(minimum, Math.min(Math.max(minimum, maximum), value));
    }

    private static boolean containsColumn(List<String> columns, String name) {
        for (String column : columns) if (name.equalsIgnoreCase(column)) return true;
        return false;
    }

    private boolean mockData() {
        return config.developer.debug && config.developer.mockProviders;
    }

    static List<TrackedPlayer> sortedEntries(Collection<TrackedPlayer> source, final String sort) {
        List<TrackedPlayer> entries = new ArrayList<TrackedPlayer>(source);
        Collections.sort(entries, new Comparator<TrackedPlayer>() {
            @Override public int compare(TrackedPlayer first, TrackedPlayer second) {
                int result;
                if (MyahConfig.OVERLAY_SORT_STARS.equals(sort)) {
                    result = Integer.compare(playerStars(second), playerStars(first));
                } else if (MyahConfig.OVERLAY_SORT_FKDR.equals(sort)) {
                    result = Double.compare(playerFkdr(second), playerFkdr(first));
                } else {
                    result = first.getName().compareToIgnoreCase(second.getName());
                }
                return result != 0 ? result : first.getName().compareToIgnoreCase(second.getName());
            }
        });
        return entries.size() <= MAX_ROWS ? entries : new ArrayList<TrackedPlayer>(entries.subList(0, MAX_ROWS));
    }

    static int panelCount(int playerCount) { return playerCount > ROWS_PER_PANEL ? 2 : 1; }
    static int rowsPerPanel(int playerCount) { return Math.min(ROWS_PER_PANEL, playerCount); }
    static int mellowHeight(int playerCount) {
        return (int) (MELLOW_HEADER_HEIGHT + Math.max(1, rowsPerPanel(playerCount)) * MELLOW_ROW_HEIGHT + 2F);
    }
    private static int playerStars(TrackedPlayer player) {
        PlayerStatsResult stats = player.getStats();
        return stats != null && stats.isAvailable() ? stats.getStars() : -1;
    }
    private static double playerFkdr(TrackedPlayer player) {
        PlayerStatsResult stats = player.getStats();
        return stats != null && stats.isAvailable() ? stats.getFkdr() : -1D;
    }

    private List<Float> widths(List<String> columns, Collection<TrackedPlayer> players,
                               QuicksandFontRenderer heading, QuicksandFontRenderer body) {
        List<Float> widths = new ArrayList<Float>();
        for (String column : columns) {
            float value = heading.width(column.toUpperCase(java.util.Locale.ROOT));
            for (TrackedPlayer player : players) value = Math.max(value, body.width(value(column, player)));
            widths.add(Math.min(100F, value + 3F));
        }
        return widths;
    }

    private String value(String column, TrackedPlayer player) {
        PlayerStatsResult stats = overrides.stats(player);
        boolean own = isOwn(player);
        if ("IGN".equalsIgnoreCase(column)) {
            return own ? ownName(overrides.name(player), player.getName(), config.fakers.nickHide, config.fakers.fakeName)
                : myahName(player, overrides.name(player), config.users.viewOtherUsers, config.users.showUsernames);
        }
        if (own && "Stars".equalsIgnoreCase(column) && config.fakers.starFaker && stats != null && stats.isAvailable()) {
            return Integer.toString(config.fakers.fakeStars);
        }
        if ("Nick".equalsIgnoreCase(column)) return nickValue(stats);
        if ("Stars".equalsIgnoreCase(column)) return myahStars(player, stats, config.users.viewOtherUsers);
        if ("FKDR".equalsIgnoreCase(column)) return ratio(stats, stats == null ? 0D : stats.getFkdr());
        if ("KDR".equalsIgnoreCase(column)) return ratio(stats, stats == null ? 0D : stats.getKdr());
        if ("WLR".equalsIgnoreCase(column)) return ratio(stats, stats == null ? 0D : stats.getWlr());
        if ("WS".equalsIgnoreCase(column) || "Winstreak".equalsIgnoreCase(column)) {
            return statsValue(stats, stats == null ? "" : Integer.toString(stats.getWinstreak()));
        }
        if ("Flags".equalsIgnoreCase(column)) return chips(overrides.flags(player));
        return "-";
    }

    static String statsValue(PlayerStatsResult stats, String availableValue) {
        if (stats == null) return "...";
        return stats.isAvailable() ? availableValue : "ERR";
    }

    static String ratio(PlayerStatsResult stats, double value) {
        return statsValue(stats, String.format(java.util.Locale.ROOT, "%.2f", value));
    }

    static String nickValue(PlayerStatsResult stats) {
        if (stats == null) return "...";
        if (stats.isNicked()) return "Nick";
        return stats.isAvailable() ? "-" : "ERR";
    }

    /** Shows two distinct tags side by side, so a myah tag stays visible next to a provider tag. */
    static String chips(List<PlayerFlag> flags) {
        List<String> tags = new ArrayList<String>();
        for (PlayerFlag flag : flags) if (!tags.contains(flag.getTag())) tags.add(flag.getTag());
        if (tags.isEmpty()) return "-";
        if (tags.size() == 1) return tags.get(0);
        String shown = tags.get(0) + " " + tags.get(1);
        return tags.size() > 2 ? shown + " +" : shown;
    }

    private static boolean isOwn(TrackedPlayer player) {
        net.minecraft.client.Minecraft minecraft = net.minecraft.client.Minecraft.getMinecraft();
        return minecraft.thePlayer != null && player.getUuid().equals(minecraft.thePlayer.getUniqueID());
    }

    /** Our own row: a Player Faker name override wins, otherwise NickHide's fake name when it is on. */
    static String ownName(String overridden, String realName, boolean nickHide, String fakeName) {
        if (overridden != null && !overridden.equals(realName)) return overridden;
        return nickHide && fakeName != null && !fakeName.isEmpty() ? fakeName : realName;
    }

    static String myahName(TrackedPlayer player, String fallback, boolean viewOtherUsers) {
        return myahName(player, fallback, viewOtherUsers, false);
    }

    /** NickHide name when published, followed by "(myah username)" unless usernames are hidden. */
    static String myahName(TrackedPlayer player, String fallback, boolean viewOtherUsers, boolean showUsername) {
        if (!viewOtherUsers || !player.isMyahUser()) return fallback;
        String name = player.getMyahDisplayName().isEmpty() ? fallback : player.getMyahDisplayName();
        return showUsername && !player.getMyahUsername().isEmpty() ? name + " (" + player.getMyahUsername() + ")" : name;
    }

    static String myahStars(TrackedPlayer player, PlayerStatsResult stats, boolean viewOtherUsers) {
        if (viewOtherUsers && player.isMyahUser() && player.getMyahStars() > 0) return Integer.toString(player.getMyahStars());
        return statsValue(stats, stats == null ? "" : Integer.toString(stats.getStars()));
    }

    private int textColor(String column, TrackedPlayer player) {
        return "IGN".equalsIgnoreCase(column) ? player.getTeamColor() : 0xFFD0D0D0;
    }
}
