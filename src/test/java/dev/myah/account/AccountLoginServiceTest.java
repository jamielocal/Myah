package dev.myah.account;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import java.net.Proxy;
import org.junit.Test;

public final class AccountLoginServiceTest {
    @Test public void extractsCodeFromRedirectUrl() {
        assertEquals("abc+123", AccountLoginService.authorizationCode("https://login.live.com/oauth20_desktop.srf?code=abc%2B123&lc=1033"));
    }

    @Test public void buildsPublicOAuthUrl() {
        assertTrue(AccountLoginService.authorizationUrl().startsWith("https://login.live.com/oauth20_authorize.srf?client_id="));
    }

    @Test public void parsesOAuthProxyTypes() {
        assertEquals(Proxy.Type.SOCKS, AccountLoginService.parseLoginProxy("socks5://127.0.0.1:1080").type());
        assertEquals(Proxy.Type.HTTP, AccountLoginService.parseLoginProxy("https://127.0.0.1:443").type());
    }

    @Test public void parsesMicrosoftCookiesWithoutIncludingOtherDomains() {
        String header = AccountLoginService.cookieHeader("[{\"domain\":\".live.com\",\"name\":\"JSH\",\"value\":\"one\"},"
            + "{\"domain\":\".example.com\",\"name\":\"tracker\",\"value\":\"two\"}]");

        assertEquals("JSH=one", header);
    }

    @Test public void extractsMicrosoftAccessTokenFromOAuthRedirect() {
        assertEquals("token+value", AccountLoginService.accessTokenFromRedirect(
            "https://login.live.com/oauth20_desktop.srf#access_token=token%2Bvalue&token_type=bearer"));
    }
}
