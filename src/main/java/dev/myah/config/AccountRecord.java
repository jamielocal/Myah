package dev.myah.config;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public final class AccountRecord {
    public String id = UUID.randomUUID().toString();
    public String username = "";
    public String uuid = "";
    public String type = "";
    public String secret = "";
    public String secondaryStatus = "--";
    /** User-chosen labels for sorting and filtering in the account manager. */
    public List<String> tags = new ArrayList<String>();
    /** Wall-clock millis of the last login through the account manager; 0 = never. */
    public long lastLogin;
    /** Wall-clock millis when {@link #secondaryStatus} (the ban check) was last updated; 0 = never. */
    public long statusCheckedAt;

    public AccountRecord() { }

    public AccountRecord(String username, String uuid, String type, String secret) {
        this.username = username; this.uuid = uuid; this.type = type; this.secret = secret;
    }
}
