package dev.myah.ui.screen;

import dev.myah.core.MyahCore;
import dev.myah.config.MyahConfig;
import dev.myah.render.RenderPrimitives;
import dev.myah.render.font.FontManager;
import dev.myah.render.hud.HudBounds;
import dev.myah.render.hud.ResourceCountRenderer;
import dev.myah.render.hud.SessionStatsRenderer;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.renderer.GlStateManager;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

/** One drag editor for the overlay, session panel, and resource panel. Disabled HUDs can be positioned too. */
public final class HudEditorScreen extends MyahScreen {
    public enum Target {
        OVERLAY("Stats Overlay"), SESSION("Session Stats"), RESOURCES("Resource Count"), BED_TRACKER("Bed Tracker"),
        MEDIA("Media Display"), STATUS_EFFECTS("Effects");
        final String label;
        Target(String label) { this.label = label; }
    }

    private final MyahCore core = MyahCore.get();
    private final MyahConfig config = core.config().get();
    private final FontManager fonts = core.fonts();
    private final ResourceCountRenderer resources = new ResourceCountRenderer(config, fonts);
    private final dev.myah.render.hud.StatusEffectsRenderer effects = new dev.myah.render.hud.StatusEffectsRenderer(config, fonts);
    private final SessionStatsRenderer session = new SessionStatsRenderer(config, core.sessionStats(), fonts);
    private final dev.myah.render.hud.BedTrackerRenderer bedTracker = new dev.myah.render.hud.BedTrackerRenderer(config, core.bedTracker(), fonts);
    private final dev.myah.render.hud.MediaDisplayRenderer media =
        new dev.myah.render.hud.MediaDisplayRenderer(config, core.music(), fonts);
    private final GuiScreen parent;
    private Target selected;
    private boolean dragging;
    private float grabX, grabY;

    public HudEditorScreen() { this(null); }
    public HudEditorScreen(GuiScreen parent) { this(parent, Target.OVERLAY); }
    public HudEditorScreen(GuiScreen parent, Target selected) { this.parent = parent; this.selected = selected; }

    @Override public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawMyahBackground();
        if (dragging) {
            HudBounds moved = bounds(selected).move(mouseX - grabX, mouseY - grabY, width, height);
            position(selected, moved.normalizedX(width), moved.normalizedY(height));
        }
        for (Target target : Target.values()) if (target != selected) drawTarget(target);
        drawTarget(selected);
        HudBounds active = bounds(selected);
        if (dragging && Math.abs(active.x + active.width / 2F - width / 2F) < 5F) {
            RenderPrimitives.rect(width / 2F, 0F, 1F, height, 0x779A9AFF);
        }
        if (dragging && Math.abs(active.y + active.height / 2F - height / 2F) < 5F) {
            RenderPrimitives.rect(0F, height / 2F, width, 1F, 0x779A9AFF);
        }
        drawToolbar();
    }

    private void drawTarget(Target target) {
        HudBounds bounds = bounds(target);
        if (target == Target.RESOURCES) resources.renderPreview(bounds.x, bounds.y);
        else if (target == Target.STATUS_EFFECTS) effects.renderPreview(bounds.x, bounds.y);
        else if (target == Target.BED_TRACKER) bedTracker.renderPreview(bounds.x, bounds.y);
        else if (target == Target.MEDIA) media.renderPreview(bounds.x, bounds.y);
        else if (target == Target.SESSION) session.renderPreview(bounds.x, bounds.y);
        else drawOverlay(bounds);
        if (target == selected) {
            int color = 0xDD9B9DFF;
            RenderPrimitives.rect(bounds.x - 2F, bounds.y - 2F, bounds.width + 4F, 1F, color);
            RenderPrimitives.rect(bounds.x - 2F, bounds.y + bounds.height + 1F, bounds.width + 4F, 1F, color);
            RenderPrimitives.rect(bounds.x - 2F, bounds.y - 1F, 1F, bounds.height + 2F, color);
            RenderPrimitives.rect(bounds.x + bounds.width + 1F, bounds.y - 1F, 1F, bounds.height + 2F, color);
        }
    }

    private void drawOverlay(HudBounds bounds) {
        GlStateManager.pushMatrix();
        try {
            GlStateManager.translate(bounds.x, bounds.y, 0F);
            GlStateManager.scale(config.overlay.scale, config.overlay.scale, 1F);
            float w = bounds.width / config.overlay.scale;
            float h = bounds.height / config.overlay.scale;
            RenderPrimitives.roundedRect(0F, 0F, w, h, 5F, 0xE00D0D15);
            RenderPrimitives.rect(0F, 0F, w, 2F, 0xFF5D5FEF);
            fonts.medium(12F).draw(config.overlay.theme + " Overlay", 9F, 9F, 0xFFF2F2F2);
            fonts.regular(10F).draw("IGN                Stars       FKDR       Tags", 9F, 30F, 0xFFBBBBCC);
            fonts.regular(10F).draw("RedPlayer        120           3.2", 9F, 49F, 0xFFFF7777);
            if (h >= 85F) fonts.regular(10F).draw("BluePlayer         85           1.8", 9F, 68F, 0xFF7799FF);
        } finally { GlStateManager.popMatrix(); }
    }

    private HudBounds bounds(Target target) {
        if (target == Target.STATUS_EFFECTS) return effects.previewBounds(width, height);
        if (target == Target.BED_TRACKER) return dev.myah.render.hud.BedTrackerRenderer.bounds(config, width, height);
        if (target == Target.MEDIA) return dev.myah.render.hud.MediaDisplayRenderer.bounds(config, width, height);
        if (target == Target.RESOURCES) return ResourceCountRenderer.bounds(config, width, height);
        if (target == Target.SESSION) return SessionStatsRenderer.bounds(config, width, height);
        boolean atmosphere = MyahConfig.OVERLAY_THEME_ATMOSPHERE.equals(config.overlay.theme);
        float w = atmosphere ? 250F : 220F;
        float h = atmosphere ? 94F : 66F;
        return HudBounds.place(config.overlay.x, config.overlay.y, w * config.overlay.scale,
            h * config.overlay.scale, width, height);
    }

    private void position(Target target, float x, float y) {
        if (target == Target.STATUS_EFFECTS) { config.statusEffects.x = x; config.statusEffects.y = y; }
        else if (target == Target.BED_TRACKER) { config.bedDistance.x = x; config.bedDistance.y = y; }
        else if (target == Target.MEDIA) { config.musicHud.x = x; config.musicHud.y = y; }
        else if (target == Target.RESOURCES) { config.resourceCount.x = x; config.resourceCount.y = y; }
        else if (target == Target.SESSION) { config.sessionStats.x = x; config.sessionStats.y = y; }
        else { config.overlay.x = x; config.overlay.y = y; }
    }

    private float chipWidth() { return Math.min(112F, (width - 28F) / Target.values().length); }
    private float chipX(int index) { return (width - chipWidth() * Target.values().length - 4F * (Target.values().length - 1)) / 2F + index * (chipWidth() + 4F); }

    private void drawToolbar() {
        RenderPrimitives.roundedRect(4F, height - 48F, width - 8F, 44F, 5F, 0xED0D0D18);
        for (Target target : Target.values()) {
            float x = chipX(target.ordinal());
            RenderPrimitives.roundedRect(x, height - 43F, chipWidth(), 19F, 3F,
                target == selected ? 0xFF5D5FEF : 0xFF242430);
            String text = target.label;
            fonts.regular(9F).draw(text, x + (chipWidth() - fonts.regular(9F).width(text)) / 2F, height - 38F, 0xFFF0F0FF);
        }
        String hint = scalable(selected)
            ? "Drag to move / Scroll: " + Math.round(scale(selected) * 100F) + "% / Esc: done"
            : "Drag any panel to move / Esc: done";
        fonts.regular(8F).draw(hint, (width - fonts.regular(8F).width(hint)) / 2F, height - 18F, 0xFFC4C5D4);
    }

    @Override protected void mouseClicked(int mouseX, int mouseY, int button) {
        if (button != 0) return;
        if (mouseY >= height - 48) {
            for (Target target : Target.values()) {
                if (mouseY >= height - 43 && mouseY <= height - 24 && mouseX >= chipX(target.ordinal())
                    && mouseX <= chipX(target.ordinal()) + chipWidth()) selected = target;
            }
            return;
        }
        Target hit = bounds(selected).contains(mouseX, mouseY) ? selected : null;
        if (hit == null) for (Target target : Target.values()) if (bounds(target).contains(mouseX, mouseY)) hit = target;
        if (hit == null) return;
        selected = hit;
        HudBounds bounds = bounds(hit);
        grabX = mouseX - bounds.x;
        grabY = mouseY - bounds.y;
        dragging = true;
    }

    @Override public void handleMouseInput() throws java.io.IOException {
        super.handleMouseInput();
        int wheel = Mouse.getEventDWheel();
        if (wheel != 0 && scalable(selected) && !dragging) {
            float current = scale(selected);
            float min = selected == Target.MEDIA ? .7F : .5F, max = selected == Target.MEDIA ? 1.5F : 2F;
            float scale = Math.max(min, Math.min(max, Math.round((current + (wheel > 0 ? .05F : -.05F)) * 100F) / 100F));
            if (selected == Target.RESOURCES) config.resourceCount.scale = scale;
            else if (selected == Target.STATUS_EFFECTS) config.statusEffects.scale = scale;
            else if (selected == Target.MEDIA) config.musicHud.scale = scale;
            else config.bedDistance.scale = scale;
            core.config().saveSoon();
        }
    }

    @Override protected void mouseReleased(int mouseX, int mouseY, int button) {
        if (button == 0 && dragging) { dragging = false; core.config().saveSoon(); }
    }

    @Override protected void keyTyped(char character, int keyCode) {
        if (keyCode == Keyboard.KEY_ESCAPE) mc.displayGuiScreen(parent);
    }

    private static boolean scalable(Target target) {
        return target == Target.RESOURCES || target == Target.BED_TRACKER || target == Target.MEDIA || target == Target.STATUS_EFFECTS;
    }

    private float scale(Target target) {
        return target == Target.RESOURCES ? config.resourceCount.scale
            : target == Target.STATUS_EFFECTS ? config.statusEffects.scale
            : target == Target.MEDIA ? config.musicHud.scale : config.bedDistance.scale;
    }

    @Override public void onGuiClosed() { media.release(); core.config().saveSoon(); }
    @Override public boolean doesGuiPauseGame() { return false; }
}
