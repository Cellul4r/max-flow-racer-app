package io.github.cellul4r.max_flow_racer.account.infrastructure.background;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

/** Two at the same time, and at most three more that wait. */
@ExtendWith(OutputCaptureExtension.class)
@Timeout(value = 20, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
class QueuedBackgroundWorkTest {
    private static final Duration LONG = Duration.ofSeconds(10);

    private final CountDownLatch serviceAnswers = new CountDownLatch(1);
    private final List<String> done = new CopyOnWriteArrayList<>();
    private final QueuedBackgroundWork background = new QueuedBackgroundWork(2, 3, LONG);

    @AfterEach
    void stopTheThreads() {
        serviceAnswers.countDown();
        background.stop();
    }

    @Test
    void theCallerGoesOnWhileTheEmailServiceHangs() {
        assertTimeoutPreemptively(Duration.ofSeconds(2), () -> background.doLater("slow", this::waitForTheService));
        assertEquals(List.of(), done);
    }

    @Test
    void oneSlowEmailDoesNotHoldUpTheNext() throws InterruptedException {
        var secondDone = new CountDownLatch(1);
        background.doLater("slow", this::waitForTheService);
        background.doLater("quick", secondDone::countDown);

        assertTrue(secondDone.await(5, TimeUnit.SECONDS));
    }

    /** Otherwise the emails would fill the memory while the service is down. */
    @Test
    void whenTooMuchIsWaitingItIsDroppedAndTheLogSaysSo(CapturedOutput log) {
        for (int i = 1; i <= 6; i++) {
            String number = "email " + i;
            background.doLater(number, () -> {
                waitForTheService();
                done.add(number);
            });
        }
        serviceAnswers.countDown();
        background.stop();

        assertEquals(List.of("email 1", "email 2", "email 3", "email 4", "email 5"), done.stream().sorted().toList());
        assertTrue(log.getOut().contains("email 6"), log.getOut());
    }

    /** A database error can quote what somebody typed, so the log names only the kind of failure. */
    @Test
    void aFailureIsLoggedWithoutItsMessageAndTheNextWorkIsDone(CapturedOutput log) {
        background.doLater("confirm-email email", () -> {
            throw new IllegalStateException("ann@school.com", new IllegalArgumentException("ann@school.com"));
        });
        background.doLater("the next one", () -> done.add("next"));
        background.stop();

        assertEquals(List.of("next"), done);
        assertTrue(log.getOut().contains("confirm-email email"), log.getOut());
        assertTrue(log.getOut().contains("IllegalStateException, IllegalArgumentException"), log.getOut());
        assertFalse(log.getAll().contains("ann@school.com"), log.getAll());
    }

    @Test
    void stoppingTheServerFirstDoesWhatIsWaiting() {
        for (int i = 0; i < 5; i++) {
            background.doLater("email", () -> {
                pause(Duration.ofMillis(100));
                done.add("sent");
            });
        }
        assertTrue(background.isRunning());

        background.stop();

        assertEquals(5, done.size());
        assertFalse(background.isRunning());
    }

    @Test
    void stoppingNeverTakesLongerThanItsLimit(CapturedOutput log) {
        var impatient = new QueuedBackgroundWork(1, 3, Duration.ofMillis(200));
        impatient.doLater("hanging", this::waitForTheService);
        impatient.doLater("waiting", () -> done.add("waiting"));

        assertTimeoutPreemptively(Duration.ofSeconds(3), () -> impatient.stop());

        assertEquals(List.of(), done);
        assertTrue(log.getOut().contains("1 waiting"), log.getOut());
    }

    /** The work reads the database, and an email of the last request counts too. */
    @Test
    void theDatabaseIsStillOpenWhileTheServerStops() {
        var closed = new AtomicBoolean();
        new ApplicationContextRunner()
                .withBean("background", QueuedBackgroundWork.class, () -> new QueuedBackgroundWork(2, 3, LONG))
                .withBean("database", AutoCloseable.class, () -> () -> closed.set(true))
                .run(context -> {
                    context.getBean("database");
                    context.getBean(QueuedBackgroundWork.class).doLater("reads the database", () -> {
                        pause(Duration.ofMillis(300));
                        done.add(closed.get() ? "closed" : "open");
                    });
                });

        assertEquals(List.of("open"), done);
        assertTrue(closed.get());
    }

    @Test
    void needsAThreadAPlaceToWaitAndALimit() {
        assertThrows(IllegalArgumentException.class, () -> new QueuedBackgroundWork(0, 3, LONG));
        assertThrows(IllegalArgumentException.class, () -> new QueuedBackgroundWork(2, 0, LONG));
        assertThrows(IllegalArgumentException.class, () -> new QueuedBackgroundWork(2, 3, null));
    }

    private void waitForTheService() {
        try {
            serviceAnswers.await();
        } catch (InterruptedException stopped) {
            Thread.currentThread().interrupt();
        }
    }

    private static void pause(Duration time) {
        try {
            Thread.sleep(time);
        } catch (InterruptedException stopped) {
            Thread.currentThread().interrupt();
        }
    }
}
