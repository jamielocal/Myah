package dev.myah.ui;

import dev.myah.core.MyahCore;
import net.minecraft.util.ResourceLocation;

/** The picture next to the client name, as chosen by the ClickGUI "Brand logo" setting. */
public final class BrandLogo {
    private static final ResourceLocation DEFAULT = new ResourceLocation("myah", "textures/gui/brand.png");
    private static final ResourceLocation SANTA = new ResourceLocation("myah", "textures/gui/icons/icon_santa.png");
    private static final ResourceLocation NEKO = new ResourceLocation("myah", "textures/gui/icons/icon_neko.png");

    private BrandLogo() { }

    public static ResourceLocation current() {
        String choice = MyahCore.get().config().get().clickGui.logo;
        if ("Santa".equals(choice)) return SANTA;
        if ("Neko".equals(choice)) return NEKO;
        return DEFAULT;
    }
}
