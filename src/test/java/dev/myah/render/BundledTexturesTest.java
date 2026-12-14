package dev.myah.render;

import java.io.InputStream;
import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;
import org.junit.Test;
import static org.junit.Assert.*;

public final class BundledTexturesTest {
    @Test public void decodesThePackagedGuiImages() throws Exception {
        for (String name : new String[] {"brand", "truepeakart", "arrow_back"}) {
            try (InputStream input = getClass().getResourceAsStream("/assets/myah/textures/gui/" + name + ".png")) {
                assertNotNull("Missing image: " + name, input);
                BufferedImage image = ImageIO.read(input);
                assertNotNull("Undecodable image: " + name, image);
                assertTrue(image.getWidth() > 0 && image.getHeight() > 0);
            }
        }
    }

    @Test public void decodesThePackagedIcons() throws Exception {
        for (String name : new String[] {"icon_santa", "icon_neko"}) {
            try (InputStream input = getClass().getResourceAsStream("/assets/myah/textures/gui/icons/" + name + ".png")) {
                assertNotNull("Missing icon: " + name, input);
                BufferedImage image = ImageIO.read(input);
                assertNotNull("Undecodable icon: " + name, image);
                assertEquals(128, image.getWidth());
                assertEquals(128, image.getHeight());
            }
        }
    }
}
