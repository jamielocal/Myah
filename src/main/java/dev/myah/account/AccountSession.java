package dev.myah.account;

import java.nio.charset.StandardCharsets;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Session;
import net.minecraftforge.fml.relauncher.ReflectionHelper;

public final class AccountSession {
    private static boolean scriptCheckActive;
    private static Session scriptCheckOriginal;
    private static Session queuedSession;

    private AccountSession() { }

    public static synchronized void useOnline(AccountLoginService.LoginResult login) {
        applyOrQueue(new Session(login.username, login.uuid, login.accessToken, "mojang"));
    }

    public static synchronized void useCracked(String username) {
        String clean = username == null ? "" : username.trim();
        if (!clean.matches("[A-Za-z0-9_]{1,16}")) throw new IllegalArgumentException("Username must be 1-16 letters, numbers, or underscores");
        applyOrQueue(new Session(clean, offlineUuid(clean).toString(), "0", "legacy"));
    }

    /** Reflects a confirmed API rename without switching accounts or replacing credentials. */
    public static synchronized void renameProfile(String uuid, String username) {
        if (!MinecraftProfileService.validName(username)) {
            throw new IllegalArgumentException("Invalid Minecraft profile name");
        }
        Session current = Minecraft.getMinecraft().getSession();
        Session renamed = renamedSession(current, uuid, username);
        if (renamed != current) {
            replace(renamed);
        }
        scriptCheckOriginal = renamedSession(scriptCheckOriginal, uuid, username);
        queuedSession = renamedSession(queuedSession, uuid, username);
    }

    private static Session renamedSession(Session session, String uuid, String username) {
        if (session == null || uuid == null || !uuid.replace("-", "").equalsIgnoreCase(session.getPlayerID().replace("-", ""))) {
            return session;
        }
        return new Session(username, session.getPlayerID(), session.getToken(), "mojang");
    }

    /** Holds account switches while an account script is using the active session context. */
    public static synchronized boolean beginScriptCheck() {
        if (scriptCheckActive) return false;
        scriptCheckActive = true;
        scriptCheckOriginal = Minecraft.getMinecraft().getSession();
        queuedSession = null;
        return true;
    }

    public static synchronized void endScriptCheck() {
        if (!scriptCheckActive) return;
        Session restore = scriptCheckOriginal;
        Session queued = queuedSession;
        scriptCheckActive = false;
        scriptCheckOriginal = null;
        queuedSession = null;
        if (restore != null) replace(restore);
        if (queued != null) replace(queued);
    }

    public static synchronized boolean isScriptCheckActive() {
        return scriptCheckActive;
    }

    public static UUID offlineUuid(String username) {
        return UUID.nameUUIDFromBytes(("OfflinePlayer:" + username).getBytes(StandardCharsets.UTF_8));
    }

    private static void replace(Session session) {
        ReflectionHelper.setPrivateValue(Minecraft.class, Minecraft.getMinecraft(), session, "session", "field_71449_j");
    }

    private static void applyOrQueue(Session session) {
        if (scriptCheckActive) queuedSession = session;
        else replace(session);
    }
}
