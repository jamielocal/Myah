package dev.myah.update;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Signature;
import java.util.Base64;
import org.junit.Test;

public final class UpdateManifestTest {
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
