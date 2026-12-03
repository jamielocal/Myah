package dev.myah.cosmetic;

import com.google.gson.Gson;
import dev.myah.config.MyahConfig;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import javax.imageio.ImageIO;
import org.junit.Test;
import static org.junit.Assert.*;

public final class CapeImagesTest {
    @Test public void everyBundledCapeIsAValidAtlasWithAUniqueId() throws Exception {
        Set<String> ids = new HashSet<String>();
        for (CapeCatalog.Entry entry : CapeCatalog.MINECRAFT) {
            assertTrue(ids.add(entry.id));
            assertFalse(entry.name.isEmpty());
            checkResource(entry.id + ".png");
        }
        for (String style : CapeCatalog.OPTIFINE_STYLES) {
            if (!"Custom".equals(style) && !"Username".equals(style)) {
                checkResource("optifine-" + style.toLowerCase(Locale.ROOT) + ".png");
            }
        }
    }

    @Test public void padsOptifineAtlasesWithoutStretchingPixels() throws Exception {
        BufferedImage original = new BufferedImage(92, 44, BufferedImage.TYPE_INT_ARGB);
        original.setRGB(21, 33, 0xFF123456);
        BufferedImage decoded = CapeImages.decode(png(original));
        assertEquals(128, decoded.getWidth());
        assertEquals(64, decoded.getHeight());
        assertEquals(0xFF123456, decoded.getRGB(21, 33));
        assertEquals(0, decoded.getRGB(127, 63));
    }

    @Test public void rejectsNonPngOversizedAndNonCapeImages() throws Exception {
        rejectImage(new byte[] { 1, 2, 3 });
        rejectImage(png(new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB)));
        rejectImage(png(new BufferedImage(2048, 1024, BufferedImage.TYPE_INT_ARGB)));
        try {
            CapeImages.readBytes(new ByteArrayInputStream(new byte[CapeImages.MAX_BYTES + 1]));
            fail("Oversized input accepted");
        } catch (IOException expected) { }
    }

    @Test public void acceptsBannerEditorLinksAndRejectsInjectedParameters() {
        assertEquals("pa", CapeImages.bannerCode("pa"));
        assertEquals("papppK", CapeImages.bannerCode("https://livzmc.net/banner?=papppK"));
        rejectBanner("pa&colTop=FFFFFF");
        rejectBanner("p");
        rejectBanner("zz");
        StringBuilder excessive = new StringBuilder();
        for (int index = 0; index < 18; index++) excessive.append("pa");
        rejectBanner(excessive.toString());
    }

    @Test public void buildsOnlyKnownProviderUrlsAndRejectsLocalPathEscapes() {
        MyahConfig.Cosmetics settings = new MyahConfig.Cosmetics();
        settings.capeSource = "OptiFine";
        settings.optifineStyle = "Username";
        assertEquals("https://s.optifine.net/capes/Steve.png", CapeImages.source(settings, "Steve"));
        settings.optifineUsername = "../Steve";
        rejectSource(settings);
        settings.capeSource = "Custom PNG";
        for (String value : new String[] { "../cape.png", "..\\cape.png", "C:\\cape.png", "https://example.com/cape.png" }) {
            settings.customFile = value;
            rejectSource(settings);
        }
        settings.customFile = "My Cape.png";
        assertEquals("file:My Cape.png", CapeImages.source(settings, "Steve"));
        settings.capeSource = "Banner";
        settings.banner = "https://livzmc.net/banner?=papppK";
        settings.colorTop = "#abcdef";
        assertEquals("https://optifine.net/showBanner?format=papppK&colTop=ABCDEF&colBottom=5C1C1C&valign=s",
            CapeImages.source(settings, "Steve"));
        settings.colorTop = "ABCDEF&x=1";
        rejectSource(settings);
        settings.capeSource = "Remote Cloak";
        settings.remoteCloakUrl = "https://raw.githubusercontent.com/myah/capes/main/sample.png";
        assertEquals(settings.remoteCloakUrl, CapeImages.source(settings, "Steve"));
        for (String value : new String[] { "http://example.com/cape.png", "file:///tmp/cape.png", "https://user:pass@example.com/cape.png", "https://example.com/cape.png#fragment" }) {
            settings.remoteCloakUrl = value;
            rejectSource(settings);
        }
    }

    @Test public void restoresSafeDefaultsFromOldAndMalformedSettings() {
        Gson gson = new Gson();
        MyahConfig old = gson.fromJson("{}", MyahConfig.class);
        old.migrate();
        assertFalse(old.cosmetics.enabled);
        assertFalse(old.cosmetics.wings);
        assertEquals("Account", old.cosmetics.capeSource);
        MyahConfig missing = gson.fromJson("{\"cosmetics\":null}", MyahConfig.class);
        missing.migrate();
        assertNotNull(missing.cosmetics);
        missing.cosmetics.wingScale = Float.NaN;
        missing.cosmetics.wingSpeed = Float.POSITIVE_INFINITY;
        missing.cosmetics.wingColor = "bad color";
        missing.cosmetics.capeSource = null;
        missing.cosmetics.minecraftCape = "missing";
        missing.migrate();
        assertEquals(1F, missing.cosmetics.wingScale, 0F);
        assertEquals(1F, missing.cosmetics.wingSpeed, 0F);
        assertEquals("B8A4E8", missing.cosmetics.wingColor);
        assertNotNull(CapeCatalog.find(missing.cosmetics.minecraftCape));
        assertEquals("Account", missing.cosmetics.capeSource);
        missing.cosmetics.capeSource = "Banner";
        missing.cosmetics.banner = "papppK";
        MyahConfig roundTrip = gson.fromJson(gson.toJson(missing), MyahConfig.class);
        roundTrip.migrate();
        assertEquals("papppK", roundTrip.cosmetics.banner);
    }

    private static void checkResource(String name) throws Exception {
        try (InputStream input = CapeImagesTest.class.getResourceAsStream("/assets/myah/textures/capes/" + name)) {
            assertNotNull("Missing " + name, input);
            BufferedImage image = CapeImages.decode(CapeImages.readBytes(input));
            assertEquals(image.getWidth() / 2, image.getHeight());
            boolean visible = false;
            int scale = image.getWidth() / 64;
            for (int x = scale; x < 11 * scale; x++) {
                for (int y = scale; y < 17 * scale; y++) visible |= image.getRGB(x, y) >>> 24 != 0;
            }
            assertTrue("Empty cape face: " + name, visible);
        }
    }

    private static byte[] png(BufferedImage image) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        ImageIO.write(image, "png", output);
        return output.toByteArray();
    }
    private static void rejectImage(byte[] bytes) {
        try { CapeImages.decode(bytes); fail("Invalid image accepted"); } catch (IOException expected) { }
    }
    private static void rejectBanner(String value) {
        try { CapeImages.bannerCode(value); fail("Invalid banner accepted"); } catch (IllegalArgumentException expected) { }
    }
    private static void rejectSource(MyahConfig.Cosmetics settings) {
        try { CapeImages.source(settings, "Steve"); fail("Invalid source accepted"); } catch (IllegalArgumentException expected) { }
    }
}
