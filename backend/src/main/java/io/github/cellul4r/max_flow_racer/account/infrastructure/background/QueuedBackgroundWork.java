package io.github.cellul4r.max_flow_racer.account.infrastructure.background;

import java.time.Duration;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.SmartLifecycle;
import org.springframework.scheduling.concurrent.CustomizableThreadFactory;

import io.github.cellul4r.max_flow_racer.account.application.gateway.BackgroundWork;
import io.github.cellul4r.max_flow_racer.account.infrastructure.FailureNames;

/**
 * A few threads of its own and a line of waiting work, so a slow email service
 * never holds up a request or the round timer. The line has an end, because it
 * would fill the memory while the service is down. It is kept only in memory:
 * stopping the server does what is waiting first, but a crash loses it.
 */
public final class QueuedBackgroundWork implements BackgroundWork, SmartLifecycle {
    private static final Logger LOG = LoggerFactory.getLogger(QueuedBackgroundWork.class);
    /** Spring stops the highest number first; the web server, with its last requests, comes before this one. */
    private static final int AFTER_THE_WEB_SERVER = DEFAULT_PHASE - 8192;

    private final ThreadPoolExecutor threads;
    private final Duration longestStop;

    public QueuedBackgroundWork(int atOnce, int mostWaiting, Duration longestStop) {
        if (atOnce < 1 || mostWaiting < 1 || longestStop == null) {
            throw new IllegalArgumentException("Background work needs a thread, a place to wait and a limit to stop");
        }
        this.threads = new ThreadPoolExecutor(atOnce, atOnce, 0, TimeUnit.SECONDS,
                new LinkedBlockingQueue<>(mostWaiting), new CustomizableThreadFactory("background-"));
        this.longestStop = longestStop;
    }

    @Override
    public void doLater(String name, Runnable work) {
        try {
            threads.execute(() -> doNow(name, work));
        } catch (RejectedExecutionException full) {
            LOG.warn("Too much background work, so this was not done: {}", name);
        }
    }

    private static void doNow(String name, Runnable work) {
        try {
            work.run();
        } catch (RuntimeException failure) {
            LOG.warn("Background work failed: {} ({})", name, FailureNames.of(failure));
        }
    }

    /** Spring calls it before it closes the database, which the waiting work still needs. */
    @Override
    public void stop() {
        threads.shutdown();
        if (!allDoneInTime()) {
            LOG.warn("Stopped before all background work was done, with {} waiting", threads.shutdownNow().size());
        }
    }

    private boolean allDoneInTime() {
        try {
            return threads.awaitTermination(longestStop.toMillis(), TimeUnit.MILLISECONDS);
        } catch (InterruptedException stopped) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    /** The threads start by themselves with the first work. */
    @Override
    public void start() {
    }

    @Override
    public boolean isRunning() {
        return !threads.isShutdown();
    }

    @Override
    public int getPhase() {
        return AFTER_THE_WEB_SERVER;
    }

    /** Stopping is final here, and Spring's tests pause an application that they use again later. */
    @Override
    public boolean isPauseable() {
        return false;
    }
}
