package dev.myah.update;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.PublicKey;
import java.security.Signature;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;

/** Signed release metadata. The signature is over a stable newline-delimited representation. */
public final class UpdateManifest {
    public final String version, url, sha256, signature;
    public final long size;
    private UpdateManifest(String version, String url, String sha256, long size, String signature) { this.version=version; this.url=url; this.sha256=sha256; this.size=size; this.signature=signature; }
    public static UpdateManifest parse(String body) {
        JsonObject object = new JsonParser().parse(body).getAsJsonObject();
        String version = value(object, "version"), url = value(object, "url"), hash = value(object, "sha256"), signature = value(object, "signature");
        long size = object.has("size") ? object.get("size").getAsLong() : -1L;
        if (!version.matches("\\d{6}-main \\(beta\\)") || !url.startsWith("https://") || !hash.matches("[0-9a-fA-F]{64}") || size < 1L || size > 104857600L || signature.isEmpty()) throw new IllegalArgumentException("Invalid update manifest");
        return new UpdateManifest(version, url, hash.toLowerCase(java.util.Locale.ROOT), size, signature);
    }
    public boolean verifies(String pem) {
        try {
            String encoded = pem.replaceAll("-----BEGIN PUBLIC KEY-----|-----END PUBLIC KEY-----|\\s", "");
            PublicKey key = KeyFactory.getInstance("RSA").generatePublic(new X509EncodedKeySpec(Base64.getDecoder().decode(encoded)));
            Signature verifier = Signature.getInstance("SHA256withRSA"); verifier.initVerify(key); verifier.update(canonical().getBytes(StandardCharsets.UTF_8));
            return verifier.verify(Base64.getDecoder().decode(signature));
        } catch (Exception failure) { return false; }
    }
    public boolean newerThan(String current) { return version.substring(0, 6).compareTo(current == null || current.length() < 6 ? "000000" : current.substring(0, 6)) > 0; }
    public String canonical() { return version + '\n' + url + '\n' + sha256 + '\n' + size + '\n'; }
    private static String value(JsonObject object, String key) { return object.has(key) && object.get(key).isJsonPrimitive() ? object.get(key).getAsString() : ""; }
}
