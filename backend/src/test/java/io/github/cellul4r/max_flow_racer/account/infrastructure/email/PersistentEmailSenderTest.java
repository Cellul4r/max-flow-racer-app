package io.github.cellul4r.max_flow_racer.account.infrastructure.email;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.ConnectException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.mail.MailSendException;

import io.github.cellul4r.max_flow_racer.account.domain.Email;

/** An email service is sometimes busy for a moment. */
@ExtendWith(OutputCaptureExtension.class)
class PersistentEmailSenderTest {
    private static final EmailMessage EMAIL = new EmailMessage("password-changed email", Email.of("ann@school.com"),
            "Changed", "Hi, https://maxflow.example/new-password#secret");
    private static final Duration SHORT = Duration.ofMillis(20);

    private final List<Long> tries = new ArrayList<>();

    @Test
    void anEmailThatIsTakenIsSentOnce() {
        failingTimes(0).send(EMAIL);

        assertEquals(1, tries.size());
    }

    /** The second pause is longer, so a busy service gets some time. */
    @Test
    void itTriesAgainAfterAPause() {
        failingTimes(2).send(EMAIL);

        assertEquals(3, tries.size());
        assertTrue(tries.get(1) - tries.get(0) >= SHORT.toNanos());
        assertTrue(tries.get(2) - tries.get(1) >= SHORT.multipliedBy(4).toNanos());
    }

    /** The receiver and the secret link are in the failure's own message too, so the log names only its kind. */
    @Test
    void afterThreeTriesTheLogSaysWhichKindOfEmailWasNotSent(CapturedOutput log) {
        failingTimes(3).send(EMAIL);

        assertEquals(3, tries.size());
        assertTrue(log.getOut().contains("password-changed email"), log.getOut());
        assertTrue(log.getOut().contains("MailSendException, ConnectException"), log.getOut());
        assertFalse(log.getAll().contains("ann@school.com"), log.getAll());
        assertFalse(log.getAll().contains("secret"), log.getAll());
    }

    @Test
    void needsASenderAndAPause() {
        assertThrows(IllegalArgumentException.class, () -> new PersistentEmailSender(null, SHORT));
        assertThrows(IllegalArgumentException.class, () -> new PersistentEmailSender(message -> { }, null));
    }

    private EmailSender failingTimes(int failures) {
        return new PersistentEmailSender(message -> {
            tries.add(System.nanoTime());
            if (tries.size() <= failures) {
                throw new MailSendException("Refused " + message.to().value() + ": " + message.text(),
                        new ConnectException("ann@school.com"));
            }
        }, SHORT);
    }
}
