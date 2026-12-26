package io.github.cellul4r.max_flow_racer.account.domain;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Optional;
import java.util.random.RandomGenerator;
import java.util.regex.Pattern;

/**
 * The secret in a link that is sent by email (HOST-AUTH HA-6): 32 random bytes
 * as 43 base64url characters. Only its {@link #digest()} is saved, so a leaked
 * database can't be used to open an account. {@link #toString()} hides the
 * value so it never reaches a log.
 */
public record LinkToken(String value) {
    private static final int BYTES = 32;
    private static final Pattern BASE64URL_43 = Pattern.compile("[A-Za-z0-9_-]{43}");

    public LinkToken {
        if (!isToken(value)) {
            throw new IllegalArgumentException("Link token must be 43 base64url characters");
        }
    }

    /** A new secret. Production passes a {@code SecureRandom}, so it can't be guessed. */
    public static LinkToken random(RandomGenerator random) {
        byte[] bytes = new byte[BYTES];
        random.nextBytes(bytes);
        return new LinkToken(Base64.getUrlEncoder().withoutPadding().encodeToString(bytes));
    }

    /** The secret that a request brought, or empty when it can't be one. */
    public static Optional<LinkToken> read(String raw) {
        return isToken(raw) ? Optional.of(new LinkToken(raw)) : Optional.empty();
    }

    /** The SHA-256 of the secret, which is what the database keeps. */
    public LinkTokenDigest digest() {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.US_ASCII));
            return new LinkTokenDigest(HexFormat.of().formatHex(hash));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("Every Java runtime provides SHA-256", exception);
        }
    }

    private static boolean isToken(String value) {
        return value != null && BASE64URL_43.matcher(value).matches();
    }

    @Override
    public String toString() {
        return "LinkToken[value=<hidden>]";
    }
}
