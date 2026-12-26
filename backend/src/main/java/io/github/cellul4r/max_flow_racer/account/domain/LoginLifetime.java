package io.github.cellul4r.max_flow_racer.account.domain;

import java.time.Duration;
import java.time.Instant;

/**
 * How long a login lasts (owner, 2026-12-26). It ends after
 * {@link #WITHOUT_ACTIVITY}, and 8 hours after it started even when the
 * person is active. They can extend it once, to 10 hours, so a stolen login
 * or a computer left open never stays logged in for longer. The end always
 * counts from the start, so extending again adds nothing.
 */
public record LoginLifetime(Instant startedAt, boolean extended) {

    /** Any request starts this time again. */
    public static final Duration WITHOUT_ACTIVITY = Duration.ofMinutes(30);

    private static final Duration LONGEST = Duration.ofHours(8);
    private static final Duration LONGEST_EXTENDED = Duration.ofHours(10);

    public LoginLifetime {
        if (startedAt == null) {
            throw new IllegalArgumentException("A login needs the time it started");
        }
    }

    /** When the login ends, however active the person is. */
    public Instant endsAt() {
        return startedAt.plus(extended ? LONGEST_EXTENDED : LONGEST);
    }

    public boolean isOverAt(Instant now) {
        return !now.isBefore(endsAt());
    }

    public boolean canExtend() {
        return !extended;
    }

    public LoginLifetime extend() {
        return new LoginLifetime(startedAt, true);
    }
}
