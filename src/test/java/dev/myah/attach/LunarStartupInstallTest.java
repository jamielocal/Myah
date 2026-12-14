package dev.myah.attach;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import static org.junit.Assert.*;

public final class LunarStartupInstallTest {
    @Rule public TemporaryFolder temporary = new TemporaryFolder();

    @Test public void embedsPathsAsJavascriptStringsWithoutLeavingTemplateMarkers() throws Exception {
        Path agent = temporary.getRoot().toPath().resolve("folder with spaces/myah-runtime-agent.jar");
        String expression = LunarSettingsBridge.expression(agent, temporary.getRoot().toPath().resolve("backup.json"), true);
        assertFalse(expression.contains("__MYAH_"));
        assertTrue(expression.contains(new com.google.gson.Gson().toJson(agent.toAbsolutePath().toString())));
        assertTrue(expression.contains("if (true)"));
    }

    @Test public void startupOnlyAcceptsMinecraft189() {
        assertTrue(LunarStartupAgent.supportsVersion("1.8.9"));
        assertFalse(LunarStartupAgent.supportsVersion("1.8"));
        assertFalse(LunarStartupAgent.supportsVersion("1.21.11"));
        assertFalse(LunarStartupAgent.supportsVersion(null));
    }
}
