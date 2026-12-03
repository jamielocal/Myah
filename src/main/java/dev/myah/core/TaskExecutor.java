package dev.myah.core;

import dev.myah.debug.MyahLog;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.RejectedExecutionException;

/** Bounded background work shared by HTTP, disk, and non-game parsing work. */
public final class TaskExecutor {
    private final ExecutorService workers = new ThreadPoolExecutor(8, 8, 30L, TimeUnit.SECONDS,
        new ArrayBlockingQueue<Runnable>(128), new NamedFactory("myah-worker"), new ThreadPoolExecutor.AbortPolicy());
    private final ScheduledExecutorService scheduler = new ScheduledThreadPoolExecutor(1, new NamedFactory("myah-scheduler"));

    public void submit(Runnable runnable) {
        try {
            workers.submit(guard(runnable));
        } catch (RejectedExecutionException rejected) {
            MyahLog.warn("Background task queue is full; skipped work", rejected);
        }
    }

    public <T> CompletableFuture<T> supply(java.util.concurrent.Callable<T> callable) {
        try {
            return CompletableFuture.supplyAsync(new java.util.function.Supplier<T>() {
            @Override
            public T get() {
                try {
                    return callable.call();
                } catch (Exception exception) {
                    throw new java.util.concurrent.CompletionException(exception);
                }
            }
            }, workers);
        } catch (RejectedExecutionException rejected) {
            CompletableFuture<T> result = new CompletableFuture<T>();
            result.completeExceptionally(rejected);
            return result;
        }
    }

    public ScheduledExecutorService scheduler() {
        return scheduler;
    }

    public int queuedTasks() {
        return ((ThreadPoolExecutor) workers).getQueue().size();
    }

    public void shutdown() {
        workers.shutdownNow();
        scheduler.shutdownNow();
    }

    private Runnable guard(final Runnable runnable) {
        return new Runnable() {
            @Override
            public void run() {
                try {
                    runnable.run();
                } catch (Throwable throwable) {
                    MyahLog.error("Background task failed", throwable);
                }
            }
        };
    }

    private static final class NamedFactory implements ThreadFactory {
        private final String prefix;
        private int number;

        private NamedFactory(String prefix) {
            this.prefix = prefix;
        }

        @Override
        public synchronized Thread newThread(Runnable runnable) {
            Thread thread = new Thread(runnable, prefix + '-' + (++number));
            thread.setDaemon(true);
            return thread;
        }
    }
}
