package dev.myah.ui.clickgui.component;

import dev.myah.api.ProviderStatus;
import dev.myah.core.MyahCore;
import dev.myah.render.font.FontManager;
import dev.myah.ui.UiTheme;
import dev.myah.ui.clickgui.ClickGuiSection;
import dev.myah.ui.clickgui.animation.Animation;
import dev.myah.ui.clickgui.animation.Easing;
import dev.myah.ui.clickgui.render.ClickGuiRenderer;
import dev.myah.ui.clickgui.render.Glyphs;
import java.util.EnumMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.util.ResourceLocation;
import org.lwjgl.opengl.GL11;

/** Narrow icon-only rail that sits beside the panel and selects the top level section. */
public final class IconRail {
    public static final float WIDTH = 40F;
    public static final float GAP = 10F;
    private static final float BUTTON = 30F;
    private static final float BUTTON_X = (WIDTH - BUTTON) / 2F;
    private static final float FIRST_BUTTON_Y = 62F;
    private static final float BUTTON_STEP = 38F;
    private static final ResourceLocation BRAND = new ResourceLocation("myah", "textures/gui/brand.png");
    private final Map<ClickGuiSection, Animation> hovers =
        new EnumMap<ClickGuiSection, Animation>(ClickGuiSection.class);
    private final Animation indicator = new Animation(FIRST_BUTTON_Y, 190L, Easing.CUBIC_OUT);
    private float height;

    public IconRail(FontManager fonts) {
        for (ClickGuiSection section : ClickGuiSection.values()) {
            hovers.put(section, new Animation(0F, 110L, Easing.CUBIC_OUT));
        }
    }

    public void layout(float height) {
        this.height = height;
    }

    public void render(ClickGuiSection selected, float mouseX, float mouseY) {
        ClickGuiRenderer.card(0F, 0F, WIDTH, height, UiTheme.WINDOW_RADIUS, UiTheme.SIDEBAR, UiTheme.BORDER);
        renderMark();

        indicator.animateTo(buttonY(selected));
        ClickGuiRenderer.rounded(0F, indicator.value() + 8F, 2F, BUTTON - 16F, 1F, UiTheme.ACCENT);

        for (ClickGuiSection section : ClickGuiSection.values()) {
            float buttonY = buttonY(section);
            boolean hovered = contains(mouseX, mouseY, BUTTON_X, buttonY, BUTTON, BUTTON);
            Animation hover = hovers.get(section);
            hover.animateTo(hovered ? 1F : 0F);
            boolean active = section == selected;
            int surface = active
                ? ClickGuiRenderer.mix(UiTheme.ELEVATED, UiTheme.ACCENT, .18F)
                : ClickGuiRenderer.mix(UiTheme.SIDEBAR, UiTheme.ELEVATED, hover.value());
            if (active || hover.value() > .01F) {
                ClickGuiRenderer.rounded(BUTTON_X, buttonY, BUTTON, BUTTON, 7F, surface);
            }
            int tint = active ? UiTheme.TEXT : ClickGuiRenderer.mix(UiTheme.DIM, UiTheme.MUTED, hover.value());
            float centerX = BUTTON_X + BUTTON / 2F;
            float centerY = buttonY + BUTTON / 2F;
            if (section == ClickGuiSection.MODULES) {
                Glyphs.listIcon(centerX - 7F, centerY - 6F, 14F, tint);
            } else {
                Glyphs.gearIcon(centerX, centerY, 14F, tint, active || hover.value() > .01F ? surface : UiTheme.SIDEBAR);
            }
        }

        renderStatusPip();
    }

    public ClickGuiSection sectionAt(float mouseX, float mouseY) {
        for (ClickGuiSection section : ClickGuiSection.values()) {
            if (contains(mouseX, mouseY, BUTTON_X, buttonY(section), BUTTON, BUTTON)) return section;
        }
        return null;
    }

    private void renderMark() {
        float centerX = WIDTH / 2F;
        float centerY = 23F;
        ClickGuiRenderer.rounded(centerX - 11F, centerY - 11F, 22F, 22F, 7F,
            ClickGuiRenderer.mix(UiTheme.ELEVATED, UiTheme.ACCENT, .3F));
        Minecraft.getMinecraft().getTextureManager().bindTexture(BRAND);
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
        GlStateManager.color(1F, 1F, 1F, ClickGuiRenderer.currentOpacity());
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
        Gui.drawModalRectWithCustomSizedTexture(Math.round(centerX - 11F), Math.round(centerY - 11F),
            0F, 0F, 22, 22, 22F, 22F);
        GlStateManager.color(1F, 1F, 1F, 1F);
    }

    private void renderStatusPip() {
        boolean online = MyahCore.get().hypixel().getStatus() == ProviderStatus.AVAILABLE;
        float centerY = height - 24F;
        ClickGuiRenderer.rounded(BUTTON_X + 3F, centerY - 12F, BUTTON - 6F, 24F, 7F, UiTheme.SIDEBAR);
        Glyphs.dot(WIDTH / 2F, centerY, 7F, online ? 0xFF98A89A : UiTheme.DISABLED);
    }

    private static float buttonY(ClickGuiSection section) {
        return FIRST_BUTTON_Y + section.ordinal() * BUTTON_STEP;
    }

    private static boolean contains(float mouseX, float mouseY, float x, float y, float width, float height) {
        return mouseX >= x && mouseX <= x + width && mouseY >= y && mouseY <= y + height;
    }
}
