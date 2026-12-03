package dev.myah.ui.clickgui.component;

import dev.myah.render.font.FontManager;
import dev.myah.render.font.QuicksandFontRenderer;
import dev.myah.ui.UiTheme;
import dev.myah.ui.clickgui.ClickGuiCategory;
import dev.myah.ui.clickgui.animation.Animation;
import dev.myah.ui.clickgui.animation.Easing;
import dev.myah.ui.clickgui.component.setting.SettingComponent;
import dev.myah.ui.clickgui.render.ClickGuiRenderer;
import dev.myah.ui.clickgui.render.Glyphs;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/** One module rendered as a self contained rounded row that expands to reveal its settings. */
public final class ModuleComponent {
    public static final float GAP = 7F;
    private static final float COMPACT_HEIGHT = 38F;
    private static final float DESCRIBED_HEIGHT = 48F;
    private static final float TOGGLE_DIAMETER = 15F;
    private static final float TOGGLE_CENTER_INSET = 23F;
    private static final float TOGGLE_HIT_WIDTH = 42F;
    private static final float SETTINGS_PADDING = 6F;
    private final String id;
    private final ClickGuiCategory category;
    private final String name;
    private final String description;
    private final QuicksandFontRenderer nameFont;
    private final QuicksandFontRenderer descriptionFont;
    private final BooleanSupplier enabled;
    private final Consumer<Boolean> toggle;
    private final Consumer<Boolean> expansionChanged;
    private final List<SettingComponent> settings = new ArrayList<SettingComponent>();
    private final Animation hover = new Animation(0F, 110L, Easing.CUBIC_OUT);
    private final Animation state = new Animation(0F, 140L, Easing.CUBIC_OUT);
    private final Animation revealedHeight = new Animation(0F, 190L, Easing.CUBIC_OUT);
    private float x;
    private float y;
    private float width;
    private boolean expanded;

    public ModuleComponent(FontManager fonts, String id, ClickGuiCategory category, String name, String description,
                           BooleanSupplier enabled, Consumer<Boolean> toggle, Consumer<Boolean> expansionChanged) {
        this.id = id;
        this.category = category;
        this.name = name;
        this.description = description == null ? "" : description;
        this.enabled = enabled;
        this.toggle = toggle;
        this.expansionChanged = expansionChanged;
        this.nameFont = fonts.medium(10.5F);
        this.descriptionFont = fonts.regular(8.5F);
        state.snap(enabled != null && enabled.getAsBoolean() ? 1F : 0F);
    }

    public ModuleComponent add(SettingComponent setting) { settings.add(setting); return this; }
    public String id() { return id; }
    public ClickGuiCategory category() { return category; }
    public String name() { return name; }
    public boolean expanded() { return expanded; }

    public boolean hasPointerCapture() {
        for (SettingComponent setting : settings) if (setting.hasPointerCapture()) return true;
        return false;
    }

    public void setExpanded(boolean expanded, boolean animate) {
        this.expanded = expanded && !settings.isEmpty();
        float target = this.expanded ? settingsHeight() : 0F;
        if (animate) revealedHeight.animateTo(target); else revealedHeight.snap(target);
    }

    public void bounds(float x, float y, float width) {
        this.x = x;
        this.y = y;
        this.width = width;
    }

    public float headerHeight() {
        if (description.isEmpty()) return COMPACT_HEIGHT;
        if (width <= 0F) return DESCRIBED_HEIGHT;
        int lines = descriptionLines().size();
        return Math.max(DESCRIBED_HEIGHT, 28F + (lines - 1) * 10F + descriptionFont.height() + 5F);
    }

    public float height() {
        revealedHeight.animateTo(expanded ? settingsHeight() : 0F);
        return headerHeight() + revealedHeight.value();
    }

    public boolean matches(String normalizedQuery) {
        if (normalizedQuery.isEmpty()) return true;
        if (name.toLowerCase(Locale.ROOT).contains(normalizedQuery)
            || description.toLowerCase(Locale.ROOT).contains(normalizedQuery)) return true;
        for (SettingComponent setting : settings) {
            if (setting.visible() && setting.matches(normalizedQuery)) return true;
        }
        return false;
    }

    public void render(float mouseX, float mouseY) {
        float headerHeight = headerHeight();
        float total = height();
        boolean headerHovered = mouseX >= x && mouseX <= x + width && mouseY >= y && mouseY <= y + headerHeight;
        hover.animateTo(headerHovered ? 1F : 0F);
        boolean on = enabled != null && enabled.getAsBoolean();
        state.animateTo(on ? 1F : 0F);
        int surface = ClickGuiRenderer.mix(UiTheme.ELEVATED, UiTheme.HOVER, hover.value());
        ClickGuiRenderer.card(x, y, width, total, 7F, surface, ClickGuiRenderer.mix(UiTheme.PANEL, UiTheme.BORDER, .8F));

        if (description.isEmpty()) {
            ClickGuiRenderer.text(nameFont, name, x + 14F, y + headerHeight / 2F - nameFont.opticalCenterY("Ag"),
                on ? UiTheme.TEXT : UiTheme.MUTED);
        } else {
            ClickGuiRenderer.text(nameFont, name, x + 14F, y + 12F, on ? UiTheme.TEXT : ClickGuiRenderer.mix(UiTheme.MUTED, UiTheme.TEXT, .4F));
            List<String> lines = descriptionLines();
            for (int index = 0; index < lines.size(); index++) {
                ClickGuiRenderer.text(descriptionFont, lines.get(index), x + 14F, y + 28F + index * 10F, UiTheme.DIM);
            }
        }

        if (enabled != null) renderToggle(mouseX, mouseY, headerHeight);
        if (hasVisibleSettings()) {
            float chevronX = x + width - (enabled == null ? TOGGLE_CENTER_INSET : TOGGLE_CENTER_INSET + 23F);
            Glyphs.chevron(chevronX, y + headerHeight / 2F, 3.5F, expanded, 1.3F,
                expanded ? UiTheme.MUTED : UiTheme.DIM);
        }

        float revealed = Math.max(0F, total - headerHeight);
        if (revealed <= .25F) return;
        ClickGuiRenderer.pushScissor(x, y + headerHeight, width, revealed);
        try {
            ClickGuiRenderer.rect(x + 12F, y + headerHeight, width - 24F, 1F, UiTheme.DIVIDER);
            layoutSettings();
            for (SettingComponent setting : settings) {
                if (!setting.visible()) continue;
                setting.render(mouseX, mouseY);
            }
        } finally {
            ClickGuiRenderer.popScissor();
        }
    }

    public boolean mouseClicked(float mouseX, float mouseY, int button) {
        float headerHeight = headerHeight();
        float revealed = revealedHeight.value();
        if (expanded && mouseX >= x && mouseX <= x + width
            && mouseY >= y + headerHeight && mouseY <= y + headerHeight + revealed) {
            layoutSettings();
            for (int index = settings.size() - 1; index >= 0; index--) {
                SettingComponent setting = settings.get(index);
                if (setting.visible() && setting.mouseClicked(mouseX, mouseY, button)) return true;
            }
        }
        if (mouseX < x || mouseX >= x + width || mouseY < y || mouseY >= y + headerHeight) return false;
        if (enabled != null && button == 0 && mouseX >= x + width - TOGGLE_HIT_WIDTH) {
            toggle.accept(!enabled.getAsBoolean());
            return true;
        }
        if (hasVisibleSettings() && (button == 0 || button == 1)) {
            expanded = !expanded;
            revealedHeight.animateTo(expanded ? settingsHeight() : 0F);
            if (!expanded) for (SettingComponent setting : settings) setting.cancelCapture();
            expansionChanged.accept(expanded);
            return true;
        }
        return false;
    }

    public boolean capturedMouseClicked(float mouseX, float mouseY, int button) {
        for (int index = settings.size() - 1; index >= 0; index--) {
            SettingComponent setting = settings.get(index);
            if (setting.hasPointerCapture() && setting.mouseClicked(mouseX, mouseY, button)) return true;
        }
        return false;
    }

    public boolean keyTyped(char character, int keyCode) {
        if (!expanded) return false;
        for (int index = settings.size() - 1; index >= 0; index--) {
            SettingComponent setting = settings.get(index);
            if (setting.visible() && setting.keyTyped(character, keyCode)) return true;
        }
        return false;
    }

    public void mouseReleased(int button) {
        for (SettingComponent setting : settings) setting.mouseReleased(button);
    }

    public void cancelCapture() {
        for (SettingComponent setting : settings) setting.cancelCapture();
    }

    private void renderToggle(float mouseX, float mouseY, float headerHeight) {
        boolean on = enabled.getAsBoolean();
        state.animateTo(on ? 1F : 0F);
        float progress = state.value();
        float centerX = x + width - TOGGLE_CENTER_INSET;
        float centerY = y + headerHeight / 2F;
        boolean hovered = mouseX >= x + width - TOGGLE_HIT_WIDTH && mouseX <= x + width
            && mouseY >= y && mouseY <= y + headerHeight;
        Glyphs.toggleSwitch(centerX, centerY, TOGGLE_DIAMETER - 1F, progress, hovered);
    }

    private float settingsHeight() {
        float result = 0F;
        for (SettingComponent setting : settings) {
            if (setting.visible()) result += setting.height();
        }
        return result <= 0F ? 0F : result + (SETTINGS_PADDING * 2F);
    }

    private boolean hasVisibleSettings() {
        for (SettingComponent setting : settings) if (setting.visible()) return true;
        return false;
    }

    /** Wraps description text inside the module header, leaving room for its switch or expand chevron. */
    private List<String> descriptionLines() {
        if (description.isEmpty()) return Collections.emptyList();
        float rightInset = enabled != null ? TOGGLE_HIT_WIDTH + 8F : TOGGLE_CENTER_INSET + 8F;
        float maxWidth = Math.max(24F, width - 14F - rightInset);
        List<String> lines = new ArrayList<String>();
        StringBuilder line = new StringBuilder();
        String[] words = description.trim().split("\\s+");
        for (String word : words) {
            String candidate = line.length() == 0 ? word : line.toString() + " " + word;
            if (descriptionFont.width(candidate) <= maxWidth) {
                if (line.length() > 0) line.append(' ');
                line.append(word);
                continue;
            }
            if (line.length() > 0) {
                lines.add(line.toString());
                line.setLength(0);
            }
            if (descriptionFont.width(word) <= maxWidth) {
                line.append(word);
                continue;
            }
            int start = 0;
            while (start < word.length()) {
                int end = start + 1;
                while (end < word.length() && descriptionFont.width(word.substring(start, end + 1)) <= maxWidth) end++;
                lines.add(word.substring(start, end));
                start = end;
            }
        }
        if (line.length() > 0) lines.add(line.toString());
        return lines.isEmpty() ? Collections.<String>emptyList() : lines;
    }

    private void layoutSettings() {
        float inset = 8F;
        float settingY = y + headerHeight() + (SETTINGS_PADDING);
        for (SettingComponent setting : settings) {
            if (!setting.visible()) continue;
            setting.bounds(x + inset, settingY, width - inset * 2F);
            settingY += setting.height();
        }
    }
}
