package dev.myah.update;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.myah.api.network.BundledCrypto;
import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.PublicKey;
import java.security.Provider;
import java.security.Signature;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;

/** Signed release metadata. The signature is over a stable newline-delimited representation. */
public final class UpdateManifest {
    public final String version, url, sha256, signature, signatureAlgorithm;
    public final long size;
    private UpdateManifest(String version, String url, String sha256, long size, String signature, String signatureAlgorithm) { this.version=version; this.url=url; this.sha256=sha256; this.size=size; this.signature=signature; this.signatureAlgorithm=signatureAlgorithm; }
    public static UpdateManifest parse(String body) {
        JsonObject object = new JsonParser().parse(body).getAsJsonObject();
        String version = value(object, "version"), url = value(object, "url"), hash = value(object, "sha256"), signature = value(object, "signature");
        long size = object.has("size") ? object.get("size").getAsLong() : -1L;
        String algorithm = object.has("signatureAlgorithm") ? value(object, "signatureAlgorithm") : "SHA256withRSA";
        if (!"SHA256withRSA".equals(algorithm) && !"ML-DSA-65".equals(algorithm)) throw new IllegalArgumentException("Unsupported update signature algorithm");
        if (!version.matches("\\d{6}-main \\(beta\\)") || !url.startsWith("https://") || !hash.matches("[0-9a-fA-F]{64}") || size < 1L || size > 104857600L || signature.isEmpty()) throw new IllegalArgumentException("Invalid update manifest");
        return new UpdateManifest(version, url, hash.toLowerCase(java.util.Locale.ROOT), size, signature, algorithm);
    }
    public boolean verifies(String pem) {
        return verifySignature(signatureAlgorithm, pem, canonical().getBytes(StandardCharsets.UTF_8), signature);
    }
    public static boolean verifySignature(String algorithm, String pem, byte[] message, String signature) {
        try {
            if (!"ML-DSA-65".equals(algorithm) && !"SHA256withRSA".equals(algorithm)) return false;
            String encoded = pem.replaceAll("-----BEGIN PUBLIC KEY-----|-----END PUBLIC KEY-----|\\s", "");
            boolean postQuantum = "ML-DSA-65".equals(algorithm);
            Provider provider = postQuantum ? BundledCrypto.provider() : null;
            KeyFactory factory = postQuantum ? KeyFactory.getInstance("ML-DSA-65", provider) : KeyFactory.getInstance("RSA");
            PublicKey key = factory.generatePublic(new X509EncodedKeySpec(Base64.getDecoder().decode(encoded)));
            Signature verifier = postQuantum ? Signature.getInstance("ML-DSA-65", provider) : Signature.getInstance("SHA256withRSA");
            verifier.initVerify(key); verifier.update(message);
            return verifier.verify(Base64.getDecoder().decode(signature));
        } catch (Exception failure) { return false; }
    }
    public boolean newerThan(String current) { return version.substring(0, 6).compareTo(current == null || current.length() < 6 ? "000000" : current.substring(0, 6)) > 0; }
    public String canonical() {
        String metadata = version + '\n' + url + '\n' + sha256 + '\n' + size + '\n';
        return "ML-DSA-65".equals(signatureAlgorithm) ? "myah-update-manifest-v2\nML-DSA-65\n" + metadata : metadata;
    }
    private static String value(JsonObject object, String key) { return object.has(key) && object.get(key).isJsonPrimitive() ? object.get(key).getAsString() : ""; }
}
