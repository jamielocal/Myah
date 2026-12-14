package dev.myah.render.hud;

import dev.myah.config.MyahConfig;
import dev.myah.render.font.FontManager;
import dev.myah.render.font.QuicksandFontRenderer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.resources.I18n;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;

/** A compact, stable list of active effects; empty during normal play without effects. */
public final class StatusEffectsRenderer {
    private final MyahConfig config;
    private final FontManager fonts;

    public StatusEffectsRenderer(MyahConfig config, FontManager fonts) {
        this.config = config;
        this.fonts = fonts;
    }

    public void render() {
        Minecraft minecraft = Minecraft.getMinecraft();
        if (!config.statusEffects.enabled || minecraft.theWorld == null || minecraft.thePlayer == null
                || minecraft.gameSettings.hideGUI) return;
        List<PotionEffect> effects = effects();
        if (effects.isEmpty()) return;
        ScaledResolution screen = new ScaledResolution(minecraft);
        HudBounds bounds = bounds(config, screen.getScaledWidth(), screen.getScaledHeight(), effects.size());
        drawEffects(bounds.x, bounds.y, effects);
    }

    public static HudBounds bounds(MyahConfig config, int width, int height, int rows) {
        return HudBounds.place(config.statusEffects.x, config.statusEffects.y,
            HudCard.WIDTH * config.statusEffects.scale, panelHeight(rows) * config.statusEffects.scale, width, height);
    }

    public HudBounds previewBounds(int width, int height) {
        int rows = effects().size();
        return bounds(config, width, height, rows == 0 ? 3 : rows);
    }

    public void renderPreview(float x, float y) {
        List<PotionEffect> effects = effects();
        if (effects.isEmpty()) {
            draw(x, y, new String[] {"Speed II", "Jump Boost V", "Invisibility"},
                new String[] {"1:24", "0:37", "0:11"}, new int[] {0xFF7CAFC6, 0xFF85BE69, 0xFFADB5C2});
        } else {
            drawEffects(x, y, effects);
        }
    }

    private List<PotionEffect> effects() {
        List<PotionEffect> result = new ArrayList<PotionEffect>();
        Minecraft minecraft = Minecraft.getMinecraft();
        if (minecraft.thePlayer != null) {
            for (PotionEffect effect : minecraft.thePlayer.getActivePotionEffects()) {
                int id = effect.getPotionID();
                if (effect.getDuration() > 0 && id >= 0 && id < Potion.potionTypes.length && Potion.potionTypes[id] != null) {
                    result.add(effect);
                }
            }
        }
        result.sort(Comparator.comparingInt(PotionEffect::getPotionID));
        return result;
    }

    private void drawEffects(float x, float y, List<PotionEffect> effects) {
        String[] labels = new String[effects.size()];
        String[] values = new String[effects.size()];
        int[] colors = new int[effects.size()];
        for (int index = 0; index < effects.size(); index++) {
            PotionEffect effect = effects.get(index);
            labels[index] = label(I18n.format(effect.getEffectName()), effect.getAmplifier());
            values[index] = duration(effect.getDuration());
            colors[index] = dev.myah.render.RenderPrimitives.mix(
                0xFF000000 | Potion.potionTypes[effect.getPotionID()].getLiquidColor(), 0xFFF0F1F5, .55F);
        }
        draw(x, y, labels, values, colors);
    }

    private void draw(float x, float y, String[] labels, String[] values, int[] colors) {
        QuicksandFontRenderer font = fonts.regular(9F), strong = fonts.medium(9F);
        for (int index = 0; index < labels.length; index++) {
            float available = HudCard.WIDTH - 30F - strong.width(values[index]);
            String text = labels[index];
            if (font.width(text) <= available) continue;
            while (!text.isEmpty() && font.width(text + "...") > available) text = text.substring(0, text.length() - 1);
            labels[index] = text + "...";
        }
        GlStateManager.pushMatrix();
        try {
            GlStateManager.translate(x, y, 0F);
            GlStateManager.scale(config.statusEffects.scale, config.statusEffects.scale, 1F);
            HudCard.draw(font, strong, 0F, 0F, "Status Effects", labels, values, colors,
                config.overlay.opacity, panelHeight(labels.length));
        } finally { GlStateManager.popMatrix(); }
    }

    static float panelHeight(int rows) { return 30F + 18F * Math.max(0, rows); }

    static String duration(int ticks) {
        long seconds = (Math.max(0L, ticks) + 19L) / 20L;
        return seconds / 60L + ":" + (seconds % 60L < 10L ? "0" : "") + seconds % 60L;
    }

    static String label(String name, int amplifier) {
        if (amplifier <= 0) return name;
        String[] levels = {"I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X"};
        return name + " " + (amplifier < levels.length ? levels[amplifier] : Long.toString((long) amplifier + 1L));
    }
}
