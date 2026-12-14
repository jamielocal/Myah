package dev.myah.lib;

import java.util.concurrent.Callable;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.ScheduledFuture;
import java.util.function.Consumer;

/** Renews a partner sign-in before it expires. */
final class PartnerSession implements AutoCloseable {
    private static final long RETRY_SECONDS = 60L;
    private static final long EARLY_SECONDS = 600L;

    private final MyahClient client;
    private final Callable<String> tickets;
    private final Consumer<Account> onSignIn;
    private final Consumer<Throwable> onError;
    private final ExecutorService io;
    private final ScheduledExecutorService timer;
    private volatile boolean closed;
    private volatile ScheduledFuture<?> renewal;

    PartnerSession(MyahClient client, Callable<String> tickets, Consumer<Account> onSignIn, Consumer<Throwable> onError,
                   ExecutorService io, ScheduledExecutorService timer) {
        this.client = client;
        this.tickets = tickets;
        this.onSignIn = onSignIn;
        this.onError = onError;
        this.io = io;
        this.timer = timer;
    }

    void start() { renew(); }

    /** Seconds to wait before renewing a token that lasts this long. */
    static long delay(long expiresIn) {
        return Math.max(RETRY_SECONDS, expiresIn > EARLY_SECONDS * 2 ? expiresIn - EARLY_SECONDS : expiresIn / 2);
    }

    private void renew() {
        if (closed) return;
        try {
            io.execute(() -> {
                try {
                    String ticket = tickets.call();
                    if (closed) return;
                    client.exchangeTicket(ticket).whenComplete((account, failure) -> {
                        if (closed) return;
                        if (failure != null) {
                            failed(failure instanceof CompletionException ? failure.getCause() : failure);
                            return;
                        }
                        if (!client.acceptPartnerSession(this, account)) return;
                        try { if (onSignIn != null) onSignIn.accept(account); }
                        finally { later(delay(account.expiresIn)); }
                    });
                } catch (Exception failure) {
                    failed(failure);
                }
            });
        } catch (RejectedExecutionException shuttingDown) {
            closed = true;
        }
    }

    private void failed(Throwable failure) {
        if (closed) return;
        try { if (onError != null) onError.accept(failure); }
        finally { later(RETRY_SECONDS); }
    }

    private void later(long seconds) {
        try {
            if (!closed) {
                renewal = timer.schedule(this::renew, seconds, TimeUnit.SECONDS);
                if (closed) renewal.cancel(false);
            }
        } catch (RejectedExecutionException shuttingDown) {
            closed = true;
        }
    }

    boolean isClosed() { return closed; }
    void cancel() {
        closed = true;
        ScheduledFuture<?> scheduled = renewal;
        if (scheduled != null) scheduled.cancel(false);
    }
    @Override public void close() { client.releasePartnerSession(this); }
}
