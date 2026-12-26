package io.github.cellul4r.max_flow_racer.account.domain;

import java.time.Duration;

/**
 * What a link in an email is for, and how long it works. A new password opens
 * the account, so that link is short-lived. Confirming an email only says that
 * the address is right, and the person may read their emails tomorrow.
 */
public enum LinkPurpose {
    NEW_PASSWORD(Duration.ofHours(1)),
    CONFIRM_EMAIL(Duration.ofHours(24));

    private final Duration works;

    LinkPurpose(Duration works) {
        this.works = works;
    }

    /** How long a link works after it was made. */
    public Duration works() {
        return works;
    }
}
