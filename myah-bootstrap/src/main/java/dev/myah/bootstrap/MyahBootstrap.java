package dev.myah.bootstrap;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLPreInitializationEvent;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.Reader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Downloads the latest Myah.Launcher.zip from GitHub releases, extracts it to
 * %LOCALAPPDATA%\myah and starts the launcher. All work runs on a background thread.
 */
@Mod(modid = MyahBootstrap.MODID, name = "Myah Bootstrap", version = "1.0.0", clientSideOnly = true, acceptedMinecraftVersions = "[1.8.9]")
public class MyahBootstrap {
    public static final String MODID = "myahbootstrap";

    private static final Logger LOG = LogManager.getLogger("MyahBootstrap");
    private static final String LATEST_API = "https://api.github.com/repos/jamielocal/Myah/releases/latest";
    private static final String ASSET_NAME = "myah.launcher.zip";
    private static final String USER_AGENT = "MyahBootstrap/1.0";

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        Thread worker = new Thread(MyahBootstrap::run, "Myah-Bootstrap");
        worker.setDaemon(true);
        worker.start();
    }

    private static void run() {
        if (!System.getProperty("os.name", "").toLowerCase().contains("win")) {
            LOG.info("Myah Launcher is Windows-only; skipping.");
            return;
        }
        String localAppData = System.getenv("LOCALAPPDATA");
        if (localAppData == null || localAppData.isEmpty()) {
            LOG.warn("LOCALAPPDATA is not set; skipping.");
            return;
        }
        File installDir = new File(localAppData, "myah");
        try {
            update(installDir);
        } catch (Exception e) {
            LOG.warn("Could not update Myah Launcher, using existing install if present: {}", e.toString());
        }
        try {
            launch(installDir);
        } catch (Exception e) {
            LOG.error("Could not start Myah Launcher: {}", e.toString());
        }
    }

    /** Downloads and extracts the latest release unless the installed tag already matches. */
    private static void update(File installDir) throws IOException {
        JsonObject release = fetchLatestRelease();
        String tag = release.get("tag_name").getAsString();
        String downloadUrl = findAssetUrl(release);
        if (downloadUrl == null) {
            throw new IOException("Release " + tag + " has no " + ASSET_NAME + " asset");
        }

        File versionFile = new File(installDir, ".version");
        if (versionFile.isFile() && tag.equals(readString(versionFile)) && findExecutable(installDir) != null) {
            LOG.info("Myah Launcher {} is up to date.", tag);
            return;
        }

        if (!installDir.isDirectory() && !installDir.mkdirs()) {
            throw new IOException("Cannot create " + installDir);
        }
        File zip = new File(installDir, "Myah.Launcher.zip.part");
        LOG.info("Downloading Myah Launcher {}...", tag);
        download(downloadUrl, zip);
        try {
            extract(zip, installDir);
        } finally {
            zip.delete();
        }
        Files.write(versionFile.toPath(), tag.getBytes(StandardCharsets.UTF_8));
        LOG.info("Installed Myah Launcher {} to {}", tag, installDir);
    }

    private static JsonObject fetchLatestRelease() throws IOException {
        HttpURLConnection connection = open(LATEST_API, "application/vnd.github+json");
        try (Reader reader = new InputStreamReader(connection.getInputStream(), StandardCharsets.UTF_8)) {
            return new JsonParser().parse(reader).getAsJsonObject();
        } finally {
            connection.disconnect();
        }
    }

    private static String findAssetUrl(JsonObject release) {
        JsonArray assets = release.getAsJsonArray("assets");
        if (assets == null) {
            return null;
        }
        for (JsonElement element : assets) {
            JsonObject asset = element.getAsJsonObject();
            if (ASSET_NAME.equalsIgnoreCase(asset.get("name").getAsString())) {
                return asset.get("browser_download_url").getAsString();
            }
        }
        return null;
    }

    private static void download(String url, File target) throws IOException {
        HttpURLConnection connection = open(url, "application/octet-stream");
        try (InputStream in = connection.getInputStream(); OutputStream out = new FileOutputStream(target)) {
            copy(in, out);
        } finally {
            connection.disconnect();
        }
    }

    /** Extracts the zip, normalising Windows-style entry separators and rejecting paths outside the target. */
    private static void extract(File zip, File targetDir) throws IOException {
        String root = targetDir.getCanonicalPath() + File.separator;
        try (ZipInputStream in = new ZipInputStream(Files.newInputStream(zip.toPath()))) {
            ZipEntry entry;
            while ((entry = in.getNextEntry()) != null) {
                String name = entry.getName().replace('\\', '/');
                File out = new File(targetDir, name);
                if (!out.getCanonicalPath().startsWith(root)) {
                    throw new IOException("Blocked zip entry outside install dir: " + name);
                }
                if (entry.isDirectory() || name.endsWith("/")) {
                    out.mkdirs();
                    continue;
                }
                File parent = out.getParentFile();
                if (parent != null && !parent.isDirectory() && !parent.mkdirs()) {
                    throw new IOException("Cannot create " + parent);
                }
                try (OutputStream os = new FileOutputStream(out)) {
                    copy(in, os);
                }
            }
        }
    }

    private static void launch(File installDir) throws IOException {
        File exe = findExecutable(installDir);
        if (exe == null) {
            LOG.warn("No Myah Launcher executable found in {}", installDir);
            return;
        }
        LOG.info("Starting {}", exe);
        new ProcessBuilder(exe.getAbsolutePath()).directory(exe.getParentFile()).start();
    }

    /** Finds the launcher exe at the install root or one folder deep (e.g. "Myah Launcher\Myah Launcher.exe"). */
    private static File findExecutable(File installDir) {
        File preferred = new File(installDir, "Myah Launcher" + File.separator + "Myah Launcher.exe");
        if (preferred.isFile()) {
            return preferred;
        }
        File[] children = installDir.listFiles();
        if (children == null) {
            return null;
        }
        for (File child : children) {
            if (child.isFile() && child.getName().toLowerCase().endsWith(".exe")) {
                return child;
            }
        }
        for (File child : children) {
            File[] nested = child.isDirectory() ? child.listFiles() : null;
            if (nested == null) {
                continue;
            }
            for (File file : nested) {
                if (file.isFile() && file.getName().toLowerCase().endsWith(".exe")) {
                    return file;
                }
            }
        }
        return null;
    }

    /** Opens a GET request; all headers must be set here, before getResponseCode() connects. */
    private static HttpURLConnection open(String url, String accept) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
        connection.setRequestProperty("User-Agent", USER_AGENT);
        connection.setRequestProperty("Accept", accept);
        connection.setConnectTimeout(10000);
        connection.setReadTimeout(30000);
        connection.setInstanceFollowRedirects(true);
        int code = connection.getResponseCode();
        if (code != HttpURLConnection.HTTP_OK) {
            connection.disconnect();
            throw new IOException("HTTP " + code + " from " + url);
        }
        return connection;
    }

    private static String readString(File file) throws IOException {
        return new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8).trim();
    }

    private static void copy(InputStream in, OutputStream out) throws IOException {
        byte[] buffer = new byte[8192];
        for (int count; (count = in.read(buffer)) >= 0; ) {
            out.write(buffer, 0, count);
        }
    }
}
