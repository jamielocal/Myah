package dev.myah.ui.screen;

import dev.myah.core.MyahCore;
import dev.myah.debug.MyahLog;
import dev.myah.notification.NotificationType;
import java.awt.Desktop;
import java.net.URI;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiYesNo;

/** Offered once at the main menu when both cryptography compatibility attempts fail. */
public final class JavaRuntimePrompt extends GuiYesNo {
    public static final String DOWNLOAD_URL = "https://adoptium.net/temurin/releases/?version=8&package=jre";

    public JavaRuntimePrompt(GuiScreen parent) {
        super((download, id) -> {
            if (download) {
                MyahCore.get().executor().submit(() -> {
                    try {
                        Desktop.getDesktop().browse(URI.create(DOWNLOAD_URL));
                    } catch (Exception failure) {
                        MyahLog.warn("Could not open the Adoptium download page", failure);
                        MyahCore.get().notifications().show("Java update",
                            "Visit adoptium.net for the latest Temurin Java 8 JRE.", NotificationType.WARNING);
                    }
                });
            }
            Minecraft.getMinecraft().displayGuiScreen(parent);
        }, "Myah needs an updated Java runtime",
            "AES-256 could not be enabled. Download the latest Adoptium Temurin Java 8 JRE, select it in your launcher, and restart Minecraft.",
            "Open Adoptium", "Continue", 0);
    }
}
