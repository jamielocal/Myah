package dev.myah.scripting;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.embedded.EmbeddedChannel;
import org.junit.Test;

import javax.crypto.Cipher;
import javax.crypto.spec.SecretKeySpec;
import java.security.KeyPairGenerator;
import java.security.PublicKey;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

public final class BuiltinAccountScriptTest {
    @Test public void parsesTypedAuthenticatedProxy() {
        BuiltinAccountScript.ProxyEntry proxy = BuiltinAccountScript.parseProxy("socks5:127.0.0.1:1080:user:pass");

        assertEquals("socks5", proxy.type);
        assertEquals("127.0.0.1", proxy.host);
        assertEquals(1080, proxy.port);
        assertEquals("user", proxy.username);
        assertEquals("pass", proxy.password);
    }

    @Test public void parsesRemoteProxyFormats() {
        assertEquals(1080, BuiltinAccountScript.parseProxy("127.0.0.1:1080").port);
        BuiltinAccountScript.ProxyEntry authenticated = BuiltinAccountScript.parseProxy("127.0.0.1:1080:user:pass");
        assertEquals("user", authenticated.username);
        assertEquals("pass", authenticated.password);
    }

    @Test public void parsesSocks5Url() {
        assertEquals("127.0.0.1", BuiltinAccountScript.parseProxy("socks5://127.0.0.1:1080").host);
    }

    @Test public void waitsTenMinutesBeforeReusingProxy() {
        String proxy = "cooldown-test:1080";
        assertTrue(BuiltinAccountScript.reserveProxy(proxy, 0L));
        assertFalse(BuiltinAccountScript.reserveProxy(proxy, 599999L));
        assertTrue(BuiltinAccountScript.reserveProxy(proxy, 600000L));
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsOutOfRangeProxyPorts() {
        BuiltinAccountScript.parseProxy("127.0.0.1:70000");
    }

    @Test public void sessionJoinPayloadUsesServerId() {
        JsonObject payload = new JsonParser().parse(BuiltinAccountScript.sessionJoinPayload("token", "profile", "hash")).getAsJsonObject();

        assertEquals("hash", payload.get("serverId").getAsString());
        assertFalse(payload.has("serverHash"));
    }

    @Test public void serverHashIncludesEncryptionRequestServerId() throws Exception {
        SecretKeySpec secretKey = new SecretKeySpec(new byte[16], "AES");
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(1024);
        PublicKey publicKey = generator.generateKeyPair().getPublic();

        assertNotEquals(BuiltinAccountScript.computeServerHash("", publicKey, secretKey),
            BuiltinAccountScript.computeServerHash("Hypixel", publicKey, secretKey));
    }

    @Test public void preservesBanDurationSuffix() {
        assertEquals("365d", BuiltinAccountScript.parseBanResult("Temporary ban: 365d"));
    }

    @Test public void treatsBlockedAsPermanentBan() {
        assertEquals("perm", BuiltinAccountScript.parseBanResult("Your account has been BLOCKED"));
    }

    @Test public void localMinecraftCipherHandlersRoundTripLoginData() throws Exception {
        SecretKeySpec key = new SecretKeySpec(new byte[16], "AES");
        byte[] plaintext = new byte[] { 1, 2, 3, 4 };
        EmbeddedChannel encrypt = new EmbeddedChannel(new BuiltinAccountScript.MinecraftCipherEncoder(
            BuiltinAccountScript.minecraftCipher(Cipher.ENCRYPT_MODE, key)));
        EmbeddedChannel decrypt = new EmbeddedChannel(new BuiltinAccountScript.MinecraftCipherDecoder(
            BuiltinAccountScript.minecraftCipher(Cipher.DECRYPT_MODE, key)));

        assertTrue(encrypt.writeOutbound(Unpooled.wrappedBuffer(plaintext)));
        ByteBuf encrypted = (ByteBuf) encrypt.readOutbound();
        assertTrue(decrypt.writeInbound(encrypted));
        ByteBuf decrypted = (ByteBuf) decrypt.readInbound();
        byte[] actual = new byte[decrypted.readableBytes()];
        decrypted.readBytes(actual);
        decrypted.release();
        assertArrayEquals(plaintext, actual);
    }
}
