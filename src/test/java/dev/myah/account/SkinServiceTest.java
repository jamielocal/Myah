package dev.myah.account;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.myah.core.TaskExecutor;
import java.io.ByteArrayOutputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.io.File;
import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;
import java.util.List;
import java.util.ArrayList;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import org.junit.Test;
import static org.junit.Assert.*;

public final class SkinServiceTest {
    @Test public void appliesUrlUploadsPngAndResetsThroughAuthenticatedMinecraftApi() throws Exception {
        TaskExecutor executor = new TaskExecutor();
        List<Connection> requests = new ArrayList<Connection>();
        SkinService service = new SkinService(executor, url -> {
            Connection request = new Connection(url, 200);
            requests.add(request);
            return request;
        });
        File png = Files.createTempFile("myah-skin-test", ".png").toFile();
        try {
            String url = "https://example.com/skin.png?name=test&model=slim";
            service.applyUrl("test-token", url, "slim").get(5, TimeUnit.SECONDS);
            JsonObject body = new JsonParser().parse(requests.get(0).output.toString("UTF-8")).getAsJsonObject();
            assertEquals(url, body.get("url").getAsString());
            assertEquals("slim", body.get("variant").getAsString());
            ImageIO.write(new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB), "png", png);
            service.applyFile("test-token", png, "classic").get(5, TimeUnit.SECONDS);
            assertTrue(requests.get(1).getRequestProperty("Content-Type").startsWith("multipart/form-data; boundary="));
            assertTrue(new String(requests.get(1).output.toByteArray(), StandardCharsets.ISO_8859_1).contains("name=\"file\""));
            service.reset("test-token").get(5, TimeUnit.SECONDS);
            assertEquals("DELETE", requests.get(2).getRequestMethod());
            assertTrue(requests.get(2).getURL().toString().endsWith("/skins/active"));
            for (Connection request : requests) {
                assertEquals("Bearer test-token", request.getRequestProperty("Authorization"));
                assertFalse(request.getInstanceFollowRedirects());
                assertTrue(request.disconnected);
            }
            assertEquals("POST", requests.get(0).getRequestMethod());
            assertEquals("POST", requests.get(1).getRequestMethod());
            assertEquals("https://api.minecraftservices.com/minecraft/profile/skins", requests.get(0).getURL().toString());
        } finally {
            Files.deleteIfExists(png.toPath());
            executor.shutdown();
        }
    }

    @Test public void rejectedSessionDoesNotReportSuccessfulSkinChange() throws Exception {
        TaskExecutor executor = new TaskExecutor();
        SkinService service = new SkinService(executor, url -> new Connection(url, 401));
        try {
            service.reset("test-token").get(5, TimeUnit.SECONDS);
            fail("Expected rejected session");
        } catch (ExecutionException failure) {
            Throwable cause = failure.getCause();
            while (cause.getCause() != null) {
                cause = cause.getCause();
            }
            assertEquals("Session rejected; sign in again", cause.getMessage());
        } finally {
            executor.shutdown();
        }
    }

    private static final class Connection extends HttpURLConnection {
        final ByteArrayOutputStream output = new ByteArrayOutputStream();
        final int status;
        boolean disconnected;
        Connection(URL url, int status) { super(url); this.status = status; }
        @Override public OutputStream getOutputStream() { return output; }
        @Override public int getResponseCode() { return status; }
        @Override public void disconnect() { disconnected = true; }
        @Override public boolean usingProxy() { return false; }
        @Override public void connect() { }
    }
}
