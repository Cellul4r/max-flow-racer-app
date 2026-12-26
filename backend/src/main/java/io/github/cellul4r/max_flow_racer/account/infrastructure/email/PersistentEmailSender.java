package io.github.cellul4r.max_flow_racer.account.infrastructure.email;

import java.time.Duration;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.retry.RetryException;
import org.springframework.core.retry.RetryPolicy;
import org.springframework.core.retry.RetryTemplate;

import io.github.cellul4r.max_flow_racer.account.infrastructure.FailureNames;

/**
 * Gives the sender inside it three tries, because an email service is
 * sometimes busy for a moment. After the last one it gives up without an
 * error: the log names the kind of email, never the receiver or the text.
 */
public final class PersistentEmailSender implements EmailSender {
    private static final Logger LOG = LoggerFactory.getLogger(PersistentEmailSender.class);
    private static final int TRIES = 3;
    private static final int EACH_PAUSE_LONGER = 4;

    private final EmailSender sender;
    private final RetryTemplate tries;

    public PersistentEmailSender(EmailSender sender, Duration firstPause) {
        if (sender == null || firstPause == null) {
            throw new IllegalArgumentException("Trying again needs a sender and a pause");
        }
        this.sender = sender;
        this.tries = new RetryTemplate(RetryPolicy.builder()
                .maxRetries(TRIES - 1L).delay(firstPause).multiplier(EACH_PAUSE_LONGER).build());
    }

    @Override
    public void send(EmailMessage message) {
        try {
            tries.execute(() -> {
                sender.send(message);
                return null;
            });
        } catch (RetryException failed) {
            LOG.warn("Not sent: {} ({})", message.name(), FailureNames.of(failed.getCause()));
        }
    }
}
