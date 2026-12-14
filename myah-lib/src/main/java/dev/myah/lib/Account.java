package dev.myah.lib;

/** A signed-in myah account. Save {@link #token} securely; it is a bearer credential. */
public final class Account {
    public final String token;
    public final String username;
    public final String role;
    /** Seconds until the token stops working; 0 for ordinary long-lived accounts. */
    public final long expiresIn;

    Account(String token, String username, String role) {
        this(token, username, role, 0L);
    }

    Account(String token, String username, String role, long expiresIn) {
        this.expiresIn = expiresIn;
        this.token = token;
        this.username = username;
        this.role = role;
    }

    @Override public String toString() { return "Account(" + username + ", " + role + ")"; }
}
