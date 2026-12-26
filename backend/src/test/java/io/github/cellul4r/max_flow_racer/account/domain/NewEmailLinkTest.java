package io.github.cellul4r.max_flow_racer.account.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Instant;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** The rules of the links in emails (HOST-AUTH HA-6). */
class NewEmailLinkTest {
    private static final Email ANN = Email.of("ann@school.com");
    private static final LinkTokenDigest DIGEST = new LinkTokenDigest("a".repeat(64));
    private static final Instant TEN = Instant.parse("2026-12-26T10:00:00Z");

    @ParameterizedTest
    @CsvSource({"NEW_PASSWORD, 2026-12-26T11:00:00Z", "CONFIRM_EMAIL, 2026-12-27T10:00:00Z"})
    void worksOneHourForAPasswordAndOneDayForAnEmail(LinkPurpose purpose, Instant end) {
        assertEquals(end, new NewEmailLink(1, ANN, purpose, DIGEST, TEN).expiresAt());
    }

    /** So nobody can flood an inbox. */
    @Test
    void anAccountGetsAtMostThreeInAnHour() {
        assertEquals(3, NewEmailLink.MOST_PER_HOUR);
        assertEquals(Instant.parse("2026-12-26T09:00:00Z"),
                new NewEmailLink(1, ANN, LinkPurpose.CONFIRM_EMAIL, DIGEST, TEN).anHourBefore());
    }

    @Test
    void needsAnAccountAReceiverAPurposeADigestAndATime() {
        assertRefused(0, ANN, LinkPurpose.NEW_PASSWORD, DIGEST, TEN);
        assertRefused(1, null, LinkPurpose.NEW_PASSWORD, DIGEST, TEN);
        assertRefused(1, ANN, null, DIGEST, TEN);
        assertRefused(1, ANN, LinkPurpose.NEW_PASSWORD, null, TEN);
        assertRefused(1, ANN, LinkPurpose.NEW_PASSWORD, DIGEST, null);
    }

    private static void assertRefused(long id, Email email, LinkPurpose purpose, LinkTokenDigest digest, Instant now) {
        assertThrows(IllegalArgumentException.class, () -> new NewEmailLink(id, email, purpose, digest, now));
    }
}
