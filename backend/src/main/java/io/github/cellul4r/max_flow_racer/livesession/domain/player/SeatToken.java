package io.github.cellul4r.max_flow_racer.livesession.domain.player;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.regex.Pattern;

/**
 * The secret in a player's seat cookie, proving which seat is theirs
 * (NFR-020, NFR-025): 32 random bytes as 43 base64url characters. Only its
 * {@link #digest()} is stored, so a leaked database cannot be used to take a
 * seat. {@link #toString()} hides the value so it never reaches a log.
 */
public record SeatToken(String value) {
    private static final Pattern BASE64URL_43 = Pattern.compile("[A-Za-z0-9_-]{43}");

    public SeatToken {
        if (value == null || !BASE64URL_43.matcher(value).matches()) {
            throw new IllegalArgumentException("Seat token must be 43 base64url characters");
        }
    }

    /** The SHA-256 of the token's characters, which is what the database keeps. */
    public SeatTokenDigest digest() {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.US_ASCII));
            return new SeatTokenDigest(HexFormat.of().formatHex(hash));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("Every Java runtime provides SHA-256", exception);
        }
    }

    @Override
    public String toString() {
        return "SeatToken[value=<hidden>]";
    }
}
