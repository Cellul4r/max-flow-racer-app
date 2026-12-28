package io.github.cellul4r.max_flow_racer.account.infrastructure.email;

import java.time.Duration;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import io.github.bucket4j.Bucket;
import io.github.bucket4j.TimeMeter;
import io.github.cellul4r.max_flow_racer.account.application.gateway.AccountEmailsGateway;
import io.github.cellul4r.max_flow_racer.account.domain.Email;
import io.github.cellul4r.max_flow_racer.account.domain.LinkToken;
import io.github.cellul4r.max_flow_racer.shared.limits.Limit;

/**
 * Lets the whole site send only so many emails with a link in an hour (SEC-4b),
 * because the email service refuses everything above its own limit, and
 * somebody could register strangers until nobody gets an email any more.
 *
 * <p>In any hour at most half of the service's limit goes to new accounts and
 * 3 of 10 to new passwords, so neither can use up the other's. The rest is for
 * the warnings that somebody may have taken an account: those are always sent.
 */
public final class LimitedAccountEmails implements AccountEmailsGateway {
    private static final Logger LOG = LoggerFactory.getLogger(LimitedAccountEmails.class);
    private static final int LEAST_PER_HOUR = 10;
    private static final Duration HOUR = Duration.ofHours(1);

    private final AccountEmailsGateway emails;
    private final Bucket confirmations;
    private final Bucket newPasswords;

    /** {@code mostPerHour} is what the email service allows for all emails together. */
    public LimitedAccountEmails(AccountEmailsGateway emails, int mostPerHour, TimeMeter time) {
        if (emails == null || time == null || mostPerHour < LEAST_PER_HOUR) {
            throw new IllegalArgumentException("The email service must allow at least " + LEAST_PER_HOUR
                    + " emails an hour (max-flow-racer.email.most-per-hour)");
        }
        this.emails = emails;
        this.confirmations = atMost(mostPerHour / 2, time);
        this.newPasswords = atMost(mostPerHour * 3 / 10, time);
    }

    /** One half at once and the other one by one, which together is never more in any hour. */
    private static Bucket atMost(int perHour, TimeMeter time) {
        return new Limit(perHour / 2, perHour / 2, HOUR).newBucket(time);
    }

    @Override
    public void confirmEmail(Email to, LinkToken link) {
        sendIfAllowed(confirmations, "confirmation email", () -> emails.confirmEmail(to, link));
    }

    @Override
    public void chooseNewPassword(Email to, LinkToken link) {
        sendIfAllowed(newPasswords, "new-password email", () -> emails.chooseNewPassword(to, link));
    }

    @Override
    public void passwordChanged(Email to) {
        emails.passwordChanged(to);
    }

    @Override
    public void googleLoginAdded(Email to) {
        emails.googleLoginAdded(to);
    }

    @Override
    public void passwordRemoved(Email to) {
        emails.passwordRemoved(to);
    }

    /** The person can ask for another one later. The log names the kind of email, never the receiver. */
    private static void sendIfAllowed(Bucket bucket, String name, Runnable send) {
        if (bucket.tryConsume(1)) {
            send.run();
        } else {
            LOG.warn("Not sent: {} (too many in the last hour)", name);
        }
    }
}
