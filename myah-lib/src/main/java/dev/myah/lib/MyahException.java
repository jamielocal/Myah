package dev.myah.lib;

import com.google.gson.JsonObject;

/** The service refused a request. {@link #status()} follows HTTP: 401 sign in, 403 not allowed, 429 slow down. */
public final class MyahException extends java.io.IOException {
    private final int status;

    public MyahException(int status, String message) {
        super(message);
        this.status = status;
    }

    public int status() { return status; }

    static MyahException of(int status, JsonObject body) {
        String message = body == null ? "" : Json.string(body, "error");
        return new MyahException(status, message.isEmpty() ? "Request failed (" + status + ")" : message);
    }
}
