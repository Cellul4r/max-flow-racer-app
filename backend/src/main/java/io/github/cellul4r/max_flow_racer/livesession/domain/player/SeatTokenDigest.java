package io.github.cellul4r.max_flow_racer.livesession.domain.player;

import java.util.regex.Pattern;

/** The SHA-256 of a {@link SeatToken} as 64 lowercase hex characters: what the database stores. */
public record SeatTokenDigest(String value) {
    private static final Pattern LOWERCASE_HEX_64 = Pattern.compile("[0-9a-f]{64}");

    public SeatTokenDigest {
        if (value == null || !LOWERCASE_HEX_64.matcher(value).matches()) {
            throw new IllegalArgumentException("Seat token digest must be 64 lowercase hex characters");
        }
    }
}
