package io.github.cellul4r.max_flow_racer.account.domain;

import java.time.Duration;
import java.time.Instant;

/**
 * A link to save before it is sent to this email. An account gets at most
 * {@value #MOST_PER_HOUR} of each purpose in an hour, so nobody can flood
 * someone's inbox.
 */
public record NewEmailLink(long accountId, Email email, LinkPurpose purpose, LinkTokenDigest digest,
        Instant createdAt) {
    public static final int MOST_PER_HOUR = 3;

    public NewEmailLink {
        if (accountId < 1 || email == null || purpose == null || digest == null || createdAt == null) {
            throw new IllegalArgumentException(
                    "A link needs an account, an email, a purpose, a digest and a time");
        }
    }

    public Instant expiresAt() {
        return createdAt.plus(purpose.works());
    }

    /** Links made after this moment count for the limit. */
    public Instant anHourBefore() {
        return createdAt.minus(Duration.ofHours(1));
    }
}
