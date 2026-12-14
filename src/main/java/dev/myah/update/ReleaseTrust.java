package dev.myah.update;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/** Public release trust anchor shipped with the mod; private signing material stays offline. */
public final class ReleaseTrust {
    public static final String PUBLIC_KEY_PEM = readPublicKey();
    /** Each build reads its own feed; the Badlion build is the Lunar build remapped, so it checks first. */
    public static final String MANIFEST_URL = "https://myah.novoline.lol/v1/update/"
        + (ReleaseTrust.class.getResource("/assets/myah/update/badlion-runtime.marker") != null ? "badlion/"
            : ReleaseTrust.class.getResource("/assets/myah/update/lunar-runtime.marker") != null ? "lunar/" : "") + "latest";

    private ReleaseTrust() { }

    private static String readPublicKey() {
        try (InputStream source = ReleaseTrust.class.getResourceAsStream("/assets/myah/update/release-public.pem")) {
            if (source == null) return "";
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            for (int count; (count = source.read(buffer)) != -1;) bytes.write(buffer, 0, count);
            return new String(bytes.toByteArray(), StandardCharsets.US_ASCII).trim();
        } catch (IOException failure) {
            return "";
        }
    }
}
