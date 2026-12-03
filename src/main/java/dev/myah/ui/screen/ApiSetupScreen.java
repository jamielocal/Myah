package dev.myah.ui.screen;

import dev.myah.api.CredentialProviderRegistration;
import dev.myah.core.MyahCore;
import dev.myah.config.CredentialState;
import dev.myah.render.font.FontManager;
import dev.myah.ui.UiTheme;
import dev.myah.ui.component.Button;
import dev.myah.ui.component.TextField;
import dev.myah.ui.component.Toggle;
import dev.myah.ui.component.UiComponent;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraft.client.gui.GuiScreen;
import org.lwjgl.input.Keyboard;

/** First-run credential setup that remains entirely inside Minecraft's normal GUI flow. */
public final class ApiSetupScreen extends MyahScreen {
    private final GuiScreen parent;
    private final FontManager fonts = MyahCore.get().fonts();
    private final List<ProviderField> providers = new ArrayList<ProviderField>();
    private Button validate;
    private Button skip;
    private volatile String status = "";

    public ApiSetupScreen(GuiScreen parent) {
        this.parent = parent;
    }

    @Override
    public void initGui() {
        super.initGui();
        Keyboard.enableRepeatEvents(true);
        providers.clear();
        for (CredentialProviderRegistration provider : MyahCore.get().credentialProviders()) {
            providers.add(new ProviderField(provider));
        }
        validate = new Button(fonts, "Save & Validate", this::saveAndValidate).primary();
        skip = new Button(fonts, "Skip for now", this::skip).ghost();
    }

    @Override
    public void onGuiClosed() {
        Keyboard.enableRepeatEvents(false);
        super.onGuiClosed();
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawMyahBackground();
        float width = 500F;
        float height = 152F + providers.size() * 72F;
        float x = (this.width - width) / 2F;
        float y = Math.max(12F, (this.height - height) / 2F);
        UiTheme.window(x, y, width, height);
        fonts.medium(19).draw("myah API Setup", x + 24F, y + 21F, UiTheme.TEXT);
        fonts.regular(10).draw("Enable only the providers you use, then enter that provider's key below.", x + 24F, y + 47F, UiTheme.MUTED);
        UiTheme.divider(x + 24F, y + 67F, width - 48F);

        float rowY = y + 82F;
        for (ProviderField provider : providers) {
            UiTheme.panel(x + 16F, rowY - 9F, width - 32F, 63F, 8F, UiTheme.PANEL);
            String name = provider.registration.getDisplayName().toUpperCase(java.util.Locale.ROOT);
            fonts.medium(10).draw(name, x + 30F, rowY, UiTheme.TEXT);
            if (provider.validated()) {
                fonts.medium(10).draw("✓", x + 36F + fonts.medium(10).width(name), rowY, 0xFF67D391);
            }
            provider.toggle.bounds(x + width - 124F, rowY - 3F, 96F, 20F).render(mouseX, mouseY, partialTicks);
            fonts.regular(9).draw(provider.description(), x + 30F, rowY + 17F, UiTheme.MUTED);
            provider.field.bounds(x + 30F, rowY + 31F, width - 60F, 25F).render(mouseX, mouseY, partialTicks);
            rowY += 72F;
        }

        validate.bounds(x + 24F, y + height - 40F, 124F, 28F).render(mouseX, mouseY, partialTicks);
        skip.bounds(x + width - 121F, y + height - 40F, 97F, 28F).render(mouseX, mouseY, partialTicks);
        if (!status.isEmpty()) fonts.regular(9).draw(status, x + 162F, y + height - 30F, UiTheme.MUTED);
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int button) throws java.io.IOException {
        super.mouseClicked(mouseX, mouseY, button);
        for (ProviderField provider : providers) {
            if (provider.toggle.mouseClicked(mouseX, mouseY, button) || provider.field.mouseClicked(mouseX, mouseY, button)) return;
        }
        if (validate.mouseClicked(mouseX, mouseY, button) || skip.mouseClicked(mouseX, mouseY, button)) return;
    }

    @Override
    protected void keyTyped(char character, int keyCode) throws java.io.IOException {
        // Escape is deliberately a safe skip, never a credential save or a return to a blank screen.
        if (keyCode == Keyboard.KEY_ESCAPE) {
            skip();
            return;
        }
        for (ProviderField provider : providers) if (provider.field.keyTyped(character, keyCode)) return;
        super.keyTyped(character, keyCode);
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }

    private void saveAndValidate() {
        for (ProviderField provider : providers) {
            provider.registration.setEnabled(provider.enabled());
            MyahCore.get().credentials().setSecret(provider.registration.getId(), provider.field.getValue());
        }
        MyahCore.get().hypixel().clearCache();
        MyahCore.get().urchin().clearCache();
        MyahCore.get().config().get().setupDismissed = true;
        MyahCore.get().config().saveSoon();
        status = "Validating in the background…";
        MyahCore.get().validateConfiguredCredentials().whenComplete((result, failure) -> {
            status = failure == null ? "Saved" : "Saved; provider validation is unavailable";
        });
    }

    private void skip() {
        MyahCore.get().config().get().setupDismissed = true;
        MyahCore.get().config().saveSoon();
        close();
    }

    private void close() {
        mc.displayGuiScreen(parent == null ? new GuiMainMenu() : parent);
    }

    private final class ProviderField {
        private final CredentialProviderRegistration registration;
        private final TextField field;
        private final Toggle toggle;

        private ProviderField(final CredentialProviderRegistration registration) {
            this.registration = registration;
            field = new TextField(fonts, registration.getDisplayName() + " API key", true);
            field.setValue(MyahCore.get().credentials().get(registration.getId()).value);
            toggle = new Toggle(fonts, "Enabled", registration::isEnabled, registration::setEnabled);
        }

        private String description() {
            return registration.getProvider().getCredentialRequirements().isEmpty()
                ? "No credentials required"
                : registration.getProvider().getCredentialRequirements().get(0).getDescription();
        }

        private boolean enabled() {
            return registration.isEnabled();
        }

        private boolean validated() {
            return MyahCore.get().credentials().get(registration.getId()).lastValidationResult == CredentialState.VALID;
        }
    }
}
