package io.github.cellul4r.max_flow_racer.account.domain;

/**
 * Who somebody is, as Google says (HOST-AUTH HA-5). {@code googleId} is
 * Google's own number for the person and never changes; their email can
 * change, or go to somebody else. {@code workspace} says that a school or a
 * company manages the address at Google.
 */
public record GoogleIdentity(String googleId, Email email, boolean emailConfirmed, boolean workspace) {
    public static final int MAX_ID_LENGTH = 255;

    private static final String GMAIL = "@gmail.com";

    public GoogleIdentity {
        if (googleId == null || googleId.isBlank() || googleId.length() > MAX_ID_LENGTH || email == null) {
            throw new IllegalArgumentException("A person at Google needs a number and an email");
        }
    }

    /**
     * Whether Google knows that the address is this person's today: it runs
     * Gmail and Workspace addresses itself. It checked any other address once,
     * maybe years ago, which is not enough to open somebody's account. This is
     * <a href="https://developers.google.com/identity/gsi/web/guides/verify-google-id-token">Google's own rule</a>.
     */
    public boolean vouchesForEmail() {
        return emailConfirmed && (workspace || email.value().endsWith(GMAIL));
    }
}
