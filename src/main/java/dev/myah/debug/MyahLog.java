package dev.myah.debug;

import dev.myah.core.MyahCore;
import dev.myah.config.MyahConfig;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

public final class MyahLog {
    private static final Logger LOGGER = LogManager.getLogger("myah");

    private MyahLog() {
    }

    public static void enableDebugForFailure(String operation, Throwable failure) {
        if (MyahCore.isAvailable()) {
            enableDebugForFailure(MyahCore.get().config().get(), operation, failure);
        }
    }

    public static void enableDebugForFailure(MyahConfig config, String operation, Throwable failure) {
        if (enableFailureDebug(config)) {
            if (MyahCore.isAvailable() && MyahCore.get().config().get() == config) {
                MyahCore.get().config().saveSoon();
            }
            LOGGER.info("Debug mode enabled after " + sanitize(operation));
        }
        // Exception messages/response bodies may contain credentials. Log type and HTTP status only.
        Throwable cause = failure;
        for (int depth = 0; cause != null && cause.getCause() != null && depth < 16; depth++) {
            cause = cause.getCause();
        }
        String detail = cause == null ? "Unknown error" : cause.getClass().getSimpleName();
        if (cause != null && cause.getMessage() != null) {
            java.util.regex.Matcher status = java.util.regex.Pattern.compile("HTTP [1-5][0-9]{2}").matcher(cause.getMessage());
            if (status.find()) {
                detail += " " + status.group();
            }
        }
        LOGGER.warn(sanitize(operation) + " failed: " + detail);
    }

    static boolean enableFailureDebug(MyahConfig config) {
        if (config.developer.debug) {
            return false;
        }
        config.developer.debug = true;
        return true;
    }

    public static void debug(String message) {
        if (MyahCore.isAvailable() && MyahCore.get().config().get().developer.debug) {
            LOGGER.info("[DEBUG] " + sanitize(message));
        }
    }

    public static void info(String message) {
        LOGGER.info(sanitize(message));
    }

    public static void warn(String message, Throwable failure) {
        enableDebugForFailure(message, failure);
        LOGGER.warn(sanitize(message), diagnosticCause(failure));
    }

    public static void warn(String message) {
        LOGGER.warn(sanitize(message));
    }

    public static void error(String message, Throwable failure) {
        enableDebugForFailure(message, failure);
        LOGGER.error(sanitize(message), diagnosticCause(failure));
    }

    private static Throwable diagnosticCause(Throwable failure) {
        if (failure == null) {
            return null;
        }
        Throwable cause = failure;
        for (int depth = 0; cause.getCause() != null && depth < 16; depth++) {
            cause = cause.getCause();
        }
        RuntimeException safe = new RuntimeException(cause.getClass().getSimpleName());
        safe.setStackTrace(cause.getStackTrace());
        return safe;
    }

    private static String sanitize(String message) {
        // Callers must never pass secrets; this additionally removes accidental Authorization fragments.
        return message == null ? "" : message.replaceAll("(?i)(api[-_ ]?key|authorization)\\s*[=:]\\s*[^\\s]+", "$1=<redacted>");
    }
}
