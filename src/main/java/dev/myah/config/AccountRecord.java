package dev.myah.config;

import java.util.UUID;

public final class AccountRecord {
    public String id = UUID.randomUUID().toString();
    public String username = "";
    public String uuid = "";
    public String type = "";
    public String secret = "";
    public String secondaryStatus = "--";

    public AccountRecord() { }

    public AccountRecord(String username, String uuid, String type, String secret) {
        this.username = username; this.uuid = uuid; this.type = type; this.secret = secret;
    }
}
