package dev.myah.config;

import dev.myah.core.TaskExecutor;
import dev.myah.debug.MyahLog;
import java.io.File;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;

/** Local account metadata and login material; values are never written to logs. */
public final class AccountsStore {
    private final Path file;
    private final TaskExecutor executor;
    private AccountsFile values = new AccountsFile();
    private boolean locked;

    public AccountsStore(File minecraftConfigDirectory, TaskExecutor executor) {
        this.file = minecraftConfigDirectory.toPath().resolve("myah").resolve("accounts.json");
        this.executor = executor;
    }

    public synchronized void load() {
        try {
            values = SecretJsonFiles.read(file, AccountsFile.class, new AccountsFile());
            locked = false;
        } catch (Exception | LinkageError failure) {
            locked = true;
            MyahLog.warn("Accounts are locked; original files are preserved. Restore the encryption key or Windows profile.");
            return;
        }
        if (values.accounts == null) values.accounts = new ArrayList<AccountRecord>();
        for (Iterator<AccountRecord> iterator = values.accounts.iterator(); iterator.hasNext();) {
            AccountRecord account = iterator.next();
            if (account == null) { iterator.remove(); continue; }
            if (account.id == null || account.id.isEmpty()) account.id = UUID.randomUUID().toString();
            if (account.username == null) account.username = "";
            if (account.type == null) account.type = "";
            if (account.secret == null) account.secret = "";
            if (account.secondaryStatus == null) account.secondaryStatus = "--";
            if (account.tags == null) account.tags = new ArrayList<String>();
        }
        if (java.nio.file.Files.exists(file)) saveAsync();
    }

    public synchronized List<AccountRecord> list() {
        return new ArrayList<AccountRecord>(values.accounts);
    }

    public synchronized void upsert(AccountRecord account) {
        if (account.id == null || account.id.isEmpty()) account.id = UUID.randomUUID().toString();
        for (int i = 0; i < values.accounts.size(); i++) {
            if (values.accounts.get(i).id.equals(account.id)) { values.accounts.set(i, account); saveAsync(); return; }
        }
        values.accounts.add(account);
        saveAsync();
    }

    public synchronized void upsertAll(List<AccountRecord> accounts) {
        boolean changed = false;
        for (AccountRecord account : accounts) {
            if (account == null) continue;
            if (account.id == null || account.id.isEmpty()) account.id = UUID.randomUUID().toString();
            boolean replaced = false;
            for (int i = 0; i < values.accounts.size(); i++) {
                if (values.accounts.get(i).id.equals(account.id)) {
                    values.accounts.set(i, account);
                    replaced = true;
                    break;
                }
            }
            if (!replaced) values.accounts.add(account);
            changed = true;
        }
        if (changed) saveAsync();
    }

    public synchronized void delete(String id) {
        for (Iterator<AccountRecord> iterator = values.accounts.iterator(); iterator.hasNext();) {
            if (iterator.next().id.equals(id)) { iterator.remove(); saveAsync(); return; }
        }
    }

    private void saveAsync() {
        if (locked) return;
        executor.submit(() -> {
            try {
                synchronized (AccountsStore.this) { if (!locked) SecretJsonFiles.write(file, values); }
            } catch (Exception exception) {
                MyahLog.warn("Could not save accounts", exception);
            }
        });
    }
}
