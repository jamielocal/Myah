package dev.myah.account;

import dev.myah.config.AccountRecord;
import dev.myah.config.AccountsStore;
import dev.myah.config.MyahConfig;
import dev.myah.core.TaskExecutor;
import dev.myah.debug.MyahLog;
import dev.myah.scripting.BuiltinAccountScript;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.GuiConnecting;
import net.minecraft.util.Session;

/** Runs the built-in account check against the active, already-authenticated session identity. */
public final class AccountStatusService {
    private final AccountsStore accounts;
    private final TaskExecutor executor;
    private final MyahConfig config;
    private boolean inFlight;
    private AccountRecord pending;

    public AccountStatusService(AccountsStore accounts, TaskExecutor executor, MyahConfig config) {
        this.accounts = accounts;
        this.executor = executor;
        this.config = config;
    }

    public boolean isAvailable() { return true; }

    public CompletableFuture<String> checkCurrent() {
        Session session = Minecraft.getMinecraft().getSession();
        if (session == null) {
            MyahLog.debug("Account check skipped because Minecraft has no active session");
            return CompletableFuture.completedFuture("");
        }
        AccountRecord account = find(session);
        if (account == null) {
            MyahLog.debug("Account check skipped because the active session is not in the account manager");
            return CompletableFuture.completedFuture("");
        }
        return check(account);
    }

    public CompletableFuture<String> check(final AccountRecord account) {
        if (account == null || !isAvailable()) {
            MyahLog.debug("Account check skipped because the account manager is unavailable");
            return CompletableFuture.completedFuture("");
        }
        if (!canCheckNow()) {
            MyahLog.debug("Account check skipped while Minecraft is connecting to or playing on a server");
            return CompletableFuture.completedFuture("");
        }
        synchronized (this) {
            if (inFlight) {
                pending = account;
                MyahLog.debug("Account check queued behind the active account check");
                return CompletableFuture.completedFuture("");
            }
            if (!AccountSession.beginScriptCheck()) {
                MyahLog.debug("Account check skipped because a session change is in progress");
                return CompletableFuture.completedFuture("");
            }
            inFlight = true;
        }
        Session session = Minecraft.getMinecraft().getSession();
        if (session == null || !canCheckNow()) {
            MyahLog.debug("Account check stopped because the active session disappeared");
            finish();
            AccountSession.endScriptCheck();
            return CompletableFuture.completedFuture("");
        }
        MyahLog.debug("Account check submitted for the active Minecraft session");
        CompletableFuture<String> future = BuiltinAccountScript.checkAsync(executor, session.getToken(),
            session.getUsername(), session.getPlayerID(), config.accountCheck.proxyFile, config.accountCheck.useBundledProxies);
        future.whenComplete((result, failure) -> Minecraft.getMinecraft().addScheduledTask(() -> {
            try {
                if (failure != null) MyahLog.warn("Built-in account check task failed", failure);
                if (failure == null && result != null && !result.trim().isEmpty()) {
                    account.secondaryStatus = result.trim();
                    account.statusCheckedAt = System.currentTimeMillis();
                    accounts.upsert(account);
                    MyahLog.debug("Account check saved status " + account.secondaryStatus);
                } else if (failure != null) {
                    MyahLog.debug("Account check worker failed before returning a status");
                } else {
                    MyahLog.debug("Account check worker returned no status");
                }
            } finally {
                AccountSession.endScriptCheck();
                AccountRecord next = finish();
                if (next != null) check(next);
            }
        }));
        return future;
    }

    private synchronized AccountRecord finish() {
        inFlight = false;
        AccountRecord next = pending;
        pending = null;
        return next;
    }

    private static boolean canCheckNow() {
        Minecraft minecraft = Minecraft.getMinecraft();
        return permitsCheck(minecraft.currentScreen instanceof GuiConnecting, minecraft.getNetHandler() != null);
    }

    static boolean permitsCheck(boolean connecting, boolean connected) {
        return !connecting && !connected;
    }

    private AccountRecord find(Session session) {
        String uuid = session.getPlayerID();
        String username = session.getUsername();
        List<AccountRecord> values = accounts.list();
        for (AccountRecord account : values) {
            if (uuid != null && uuid.equalsIgnoreCase(account.uuid)) return account;
            if (username != null && username.equalsIgnoreCase(account.username)) return account;
        }
        return null;
    }
}
