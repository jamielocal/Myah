package dev.myah.update;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Signature;
import java.security.Provider;
import java.security.Security;
import dev.myah.api.network.BundledCrypto;
import java.util.Base64;
import java.io.InputStream;
import java.io.ByteArrayOutputStream;
import org.junit.Test;

public final class UpdateManifestTest {
    /** Fixture signed by OpenSSL 3.5.7, independently of the bundled Java provider. */
    @Test public void verifiesOpenSslMlDsaFixture() throws Exception {
        UpdateManifest manifest = UpdateManifest.parse(resource("openssl-mldsa65-manifest.json"));
        assertTrue(manifest.verifies(resource("openssl-mldsa65-public.pem")));
    }

    private static String resource(String name) throws Exception {
        try (InputStream source = UpdateManifestTest.class.getResourceAsStream(name)) {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            for (int count; (count = source.read(buffer)) != -1;) bytes.write(buffer, 0, count);
            return new String(bytes.toByteArray(), StandardCharsets.UTF_8);
        }
    }

    @Test public void verifiesMlDsaAndRejectsTamperingAndDowngrades() throws Exception {
        Provider global = Security.getProvider("BC");
        Provider provider = BundledCrypto.provider();
        KeyPair key = KeyPairGenerator.getInstance("ML-DSA-65", provider).generateKeyPair();
        String json = "{\"signatureAlgorithm\":\"ML-DSA-65\",\"version\":\"260907-main (beta)\",\"url\":\"https://updates.example/myah.jar\",\"sha256\":\"0000000000000000000000000000000000000000000000000000000000000000\",\"size\":42,\"signature\":\"eA==\"}";
        Signature signer = Signature.getInstance("ML-DSA-65", provider);
        signer.initSign(key.getPrivate());
        signer.update(UpdateManifest.parse(json).canonical().getBytes(StandardCharsets.UTF_8));
        String signed = json.replace("eA==", Base64.getEncoder().encodeToString(signer.sign()));
        String pem = pem(key);
        assertTrue(UpdateManifest.parse(signed).verifies(pem));
        assertFalse(UpdateManifest.parse(signed.replace("myah.jar", "other.jar")).verifies(pem));
        assertFalse(UpdateManifest.parse(signed.replace("\"size\":42", "\"size\":43")).verifies(pem));
        assertFalse(UpdateManifest.parse(signed.replace("260907", "260908")).verifies(pem));
        assertFalse(UpdateManifest.parse(signed.replace("\"signatureAlgorithm\":\"ML-DSA-65\",", "")).verifies(pem));
        assertFalse(UpdateManifest.parse(signed).verifies(pem(KeyPairGenerator.getInstance("ML-DSA-65", provider).generateKeyPair())));
        assertFalse(UpdateManifest.parse(json).verifies(pem));
        org.junit.Assert.assertSame(global, Security.getProvider("BC"));
    }

    @Test(expected = IllegalArgumentException.class) public void rejectsUnknownSignatureAlgorithms() {
        UpdateManifest.parse("{\"signatureAlgorithm\":\"none\"}");
    }

    private static String pem(KeyPair key) {
        return "-----BEGIN PUBLIC KEY-----\n" + Base64.getEncoder().encodeToString(key.getPublic().getEncoded()) + "\n-----END PUBLIC KEY-----";
    }

    @Test public void acceptsOnlyAValidSignedHttpsManifest() throws Exception {
        String json = "{\"version\":\"260907-main (beta)\",\"url\":\"https://updates.example/myah.jar\",\"sha256\":\"0000000000000000000000000000000000000000000000000000000000000000\",\"size\":42,\"signature\":\"eA==\"}";
        UpdateManifest unsigned = UpdateManifest.parse(json);
        KeyPair key = KeyPairGenerator.getInstance("RSA").generateKeyPair();
        Signature signer = Signature.getInstance("SHA256withRSA"); signer.initSign(key.getPrivate()); signer.update(unsigned.canonical().getBytes(StandardCharsets.UTF_8));
        String signature = Base64.getEncoder().encodeToString(signer.sign());
        UpdateManifest manifest = UpdateManifest.parse(json.replace("eA==", signature));
        String pem = "-----BEGIN PUBLIC KEY-----\n" + Base64.getEncoder().encodeToString(key.getPublic().getEncoded()) + "\n-----END PUBLIC KEY-----";
        assertTrue(manifest.verifies(pem));
        assertTrue(manifest.newerThan("260906-main (beta)"));
        assertFalse(manifest.newerThan("260907-main (beta)"));
    }

    @Test(expected = IllegalArgumentException.class) public void rejectsNonHttpsDownloads() {
        UpdateManifest.parse("{\"version\":\"260907-main (beta)\",\"url\":\"http://updates.example/myah.jar\",\"sha256\":\"0000000000000000000000000000000000000000000000000000000000000000\",\"size\":42,\"signature\":\"eA==\"}");
    }
}
