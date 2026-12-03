package dev.myah.ui.clickgui.component;

import dev.myah.render.font.FontManager;
import dev.myah.render.font.QuicksandFontRenderer;
import dev.myah.ui.UiTheme;
import dev.myah.ui.clickgui.ClickGuiCategory;
import dev.myah.ui.clickgui.ClickGuiSection;
import dev.myah.ui.clickgui.animation.Animation;
import dev.myah.ui.clickgui.animation.Easing;
import dev.myah.ui.clickgui.render.ClickGuiRenderer;
import java.util.EnumMap;
import java.util.Map;

/** Bordered list card holding the categories of the active section. */
public final class CategoryCard {
    public static final float WIDTH = 156F;
    private static final float ROW_HEIGHT = 26F;
    private static final float LIST_TOP = 44F;
    private final QuicksandFontRenderer headingFont;
    private final QuicksandFontRenderer itemFont;
    private final Map<ClickGuiCategory, Animation> hovers =
        new EnumMap<ClickGuiCategory, Animation>(ClickGuiCategory.class);
    private final Animation indicator = new Animation(0F, 170L, Easing.CUBIC_OUT);
    private boolean indicatorReady;
    private float x;
    private float y;
    private float height;

    public CategoryCard(FontManager fonts) {
        headingFont = fonts.medium(12F);
        itemFont = fonts.regular(10F);
        for (ClickGuiCategory category : ClickGuiCategory.values()) {
            hovers.put(category, new Animation(0F, 110L, Easing.CUBIC_OUT));
        }
    }

    public void bounds(float x, float y, float height) {
        this.x = x;
        this.y = y;
        this.height = height;
    }

    public void render(ClickGuiSection section, ClickGuiCategory selected, float mouseX, float mouseY) {
        ClickGuiCategory[] categories = section.categories();
        if (categories.length == 0) return;
        ClickGuiRenderer.card(x, y, WIDTH, height, 6F, UiTheme.PANEL, UiTheme.BORDER);
        ClickGuiRenderer.text(headingFont, "Categories", x + 16F, y + 15F, UiTheme.TEXT);

        float target = rowY(categories, selected);
        if (!indicatorReady) {
            indicator.snap(target);
            indicatorReady = true;
        } else {
            indicator.animateTo(target);
        }
        ClickGuiRenderer.rounded(x + 9F, indicator.value() + 7F, 2F, ROW_HEIGHT - 14F, 1F, UiTheme.ACCENT);

        for (ClickGuiCategory category : categories) {
            float rowY = rowY(categories, category);
            boolean hovered = contains(mouseX, mouseY, x + 8F, rowY, WIDTH - 16F, ROW_HEIGHT);
            Animation hover = hovers.get(category);
            hover.animateTo(hovered ? 1F : 0F);
            boolean active = category == selected;
            if (!active && hover.value() > .01F) {
                ClickGuiRenderer.rounded(x + 8F, rowY, WIDTH - 16F, ROW_HEIGHT, 4F,
                    ClickGuiRenderer.mix(UiTheme.PANEL, UiTheme.ELEVATED, hover.value()));
            }
            int tint = active ? UiTheme.ACCENT : ClickGuiRenderer.mix(UiTheme.MUTED, UiTheme.TEXT, hover.value());
            ClickGuiRenderer.text(itemFont, category.title(), x + 20F,
                rowY + (ROW_HEIGHT - itemFont.height()) / 2F, tint);
        }
    }

    public ClickGuiCategory categoryAt(ClickGuiSection section, float mouseX, float mouseY) {
        ClickGuiCategory[] categories = section.categories();
        for (ClickGuiCategory category : categories) {
            if (contains(mouseX, mouseY, x + 8F, rowY(categories, category), WIDTH - 16F, ROW_HEIGHT)) return category;
        }
        return null;
    }

    /** Drops the slide animation so a section change does not animate between unrelated lists. */
    public void resetIndicator() { indicatorReady = false; }

    private float rowY(ClickGuiCategory[] categories, ClickGuiCategory category) {
        for (int index = 0; index < categories.length; index++) {
            if (categories[index] == category) return y + LIST_TOP + index * ROW_HEIGHT;
        }
        return y + LIST_TOP;
    }

    private static boolean contains(float mouseX, float mouseY, float x, float y, float width, float height) {
        return mouseX >= x && mouseX <= x + width && mouseY >= y && mouseY <= y + height;
    }
}
